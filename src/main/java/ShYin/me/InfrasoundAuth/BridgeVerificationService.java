package ShYin.me.InfrasoundAuth;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.sql.*;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

public class BridgeVerificationService {

    @SuppressWarnings("SpellCheckingInspection")
    private static final String ALGO = "HmacSHA256";

    private final InfrasoundAuth plugin;
    public BridgeVerificationService(InfrasoundAuth plugin) { this.plugin = plugin; }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("bridge-verification.enabled", false);
    }

    public boolean isDatabase() {
        String t = plugin.getConfig().getString("bridge-verification.type", "file").toLowerCase(Locale.ROOT);
        return "database".equals(t) || "db".equals(t);
    }

    // ============ 门票 ============
    public void issueTicket(Player p) {
        if (!isEnabled()) return;
        PlayerRecord r = plugin.data().getByName(p.getName());
        long now = System.currentTimeMillis();
        long exp = now + Math.max(1L,
                plugin.getConfig().getLong("multi-server.backend-verified-window-seconds", 300L)) * 1000L;
        String gen = r == null || r.generatedUuid == null ? "" : r.generatedUuid;
        String ip = p.getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
        String nonce = UUID.randomUUID().toString();
        String payload = ticketPayload(p.getName(), p.getUniqueId().toString(), gen, ip, now, exp, nonce);
        String sig = sign(payload);
        if (sig.isEmpty()) return;
        if (isDatabase()) {
            saveDbTicket(p.getName(), p.getUniqueId(), gen, ip, now, exp, nonce, sig);
        } else {
            saveFileTicket(p.getName(), p.getUniqueId(), gen, ip, now, exp, nonce, sig);
        }
    }

    public boolean consumeTicket(String name, UUID uuid, String ip) {
        if (!isEnabled()) return true;
        return isDatabase() ? consumeDbTicket(name, uuid, ip) : consumeFileTicket(name, uuid, ip);
    }

    // ============ 记住状态 ============
    public void publishRemember(Player p, boolean on, String ip, long until) {
        if (!isEnabled()) return;
        long now = System.currentTimeMillis();
        String payload = rememberPayload(p.getName(), p.getUniqueId().toString(), on, ip, until, now);
        String sig = sign(payload);
        if (sig.isEmpty()) return;
        File folder = bridgeFolder();
        if (!folder.exists() && !folder.mkdirs()) return;
        YamlConfiguration c = new YamlConfiguration();
        c.set("name", p.getName());
        c.set("uuid", p.getUniqueId().toString());
        c.set("on", on);
        c.set("ip", ip);
        c.set("until", until);
        c.set("updated", now);
        c.set("signature", sig);
        File target = new File(folder, "remember-" + safe(p.getName()) + "-" + p.getUniqueId() + ".yml");
        try {
            File tmp = new File(folder, target.getName() + ".tmp");
            c.save(tmp);
            try {
                Files.move(tmp.toPath(), target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Bridge remember save failed: " + e.getMessage());
        }
    }

    public void importRemember(Player p, PlayerRecord r) {
        if (!isEnabled() || r == null) return;
        File file = new File(bridgeFolder(),
                "remember-" + safe(p.getName()) + "-" + p.getUniqueId() + ".yml");
        if (!file.exists()) return;
        YamlConfiguration c = YamlConfiguration.loadConfiguration(file);
        String name = c.getString("name", "");
        String uuid = c.getString("uuid", "");
        boolean on = c.getBoolean("on", false);
        String ip = c.getString("ip", "");
        long until = c.getLong("until", 0L);
        long upd = c.getLong("updated", 0L);
        String sig = c.getString("signature", "");
        String payload = rememberPayload(name, uuid, on, ip, until, upd);
        if (!name.equalsIgnoreCase(p.getName())
                || !uuid.equalsIgnoreCase(p.getUniqueId().toString())
                || upd <= 0 || sig.isEmpty()
                || !MessageDigest.isEqual(
                sig.getBytes(StandardCharsets.UTF_8),
                sign(payload).getBytes(StandardCharsets.UTF_8))) {
            plugin.getLogger().warning("Ignored invalid bridge remember state for " + p.getName());
            return;
        }
        if (on && until <= System.currentTimeMillis()) {
            r.rememberLogin = false; r.rememberIp = ""; r.rememberUntil = 0;
        } else {
            r.rememberLogin = on; r.rememberIp = on ? ip : ""; r.rememberUntil = on ? until : 0;
        }
        plugin.data().put(r);
        plugin.data().save();
    }

    // ============ 文件门票 ============
    private void saveFileTicket(String name, UUID uuid, String gen, String ip,
                                long verifiedAt, long expiresAt, String nonce, String sig) {
        File folder = bridgeFolder();
        if (!folder.exists() && !folder.mkdirs()) return;
        YamlConfiguration c = new YamlConfiguration();
        c.set("name", name);
        c.set("uuid", uuid.toString());
        c.set("gen", gen);
        c.set("ip", ip);
        c.set("verified", verifiedAt);
        c.set("expires", expiresAt);
        c.set("nonce", nonce);
        c.set("signature", sig);
        File target = new File(folder, safe(name) + "-" + uuid + ".yml");
        try {
            File tmp = new File(folder, target.getName() + ".tmp");
            c.save(tmp);
            try {
                Files.move(tmp.toPath(), target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Bridge ticket save failed: " + e.getMessage());
        }
    }

    private boolean consumeFileTicket(String name, UUID uuid, String ip) {
        File f = new File(bridgeFolder(), safe(name) + "-" + uuid + ".yml");
        if (!f.exists()) return false;
        YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
        String nm = c.getString("name", "");
        String uu = c.getString("uuid", "");
        String gen = c.getString("gen", "");
        String tip = c.getString("ip", "");
        long va = c.getLong("verified", 0);
        long ea = c.getLong("expires", 0);
        String nonce = c.getString("nonce", "");
        String sig = c.getString("signature", "");
        boolean ok = !nm.isBlank() && nm.equalsIgnoreCase(name)
                && ea >= System.currentTimeMillis() && !nonce.isBlank() && !sig.isBlank();
        if (ok && plugin.getConfig().getBoolean("bridge-verification.require-uuid-match", true))
            ok = uu.equalsIgnoreCase(uuid.toString());
        if (ok && plugin.getConfig().getBoolean("bridge-verification.require-ip-match", true))
            ok = tip.equals(ip == null ? "" : ip);
        if (ok) {
            ok = MessageDigest.isEqual(
                    sig.getBytes(StandardCharsets.UTF_8),
                    sign(ticketPayload(nm, uu, gen, tip, va, ea, nonce)).getBytes(StandardCharsets.UTF_8));
        }
        if (ok && plugin.getConfig().getBoolean("bridge-verification.consume-on-success", true)) {
            try { Files.deleteIfExists(f.toPath()); } catch (IOException ignored) {}
        } else if (!ok && ea < System.currentTimeMillis()) {
            try { Files.deleteIfExists(f.toPath()); } catch (IOException ignored) {}
        }
        return ok;
    }

    // ============ 数据库门票 ============
    private void saveDbTicket(String name, UUID uuid, String gen, String ip,
                              long verifiedAt, long expiresAt, String nonce, String sig) {
        try (Connection conn = openBridgeDb()) {
            ensureSchema(conn);
            String key = ticketKey(name, uuid);
            try (PreparedStatement del = conn.prepareStatement(
                    "DELETE FROM infrasound_bridge_tickets WHERE ticket_key=?")) {
                del.setString(1, key);
                del.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO infrasound_bridge_tickets "
                            + "(ticket_key,name,uuid,gen,ip,verified,expires,nonce,signature) VALUES (?,?,?,?,?,?,?,?,?)")) {
                ps.setString(1, key);
                ps.setString(2, name);
                ps.setString(3, uuid.toString());
                ps.setString(4, gen);
                ps.setString(5, ip);
                ps.setLong(6, verifiedAt);
                ps.setLong(7, expiresAt);
                ps.setString(8, nonce);
                ps.setString(9, sig);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Bridge DB ticket save failed: " + e.getMessage());
        }
    }

    private boolean consumeDbTicket(String name, UUID uuid, String ip) {
        String key = ticketKey(name, uuid);
        try (Connection conn = openBridgeDb()) {
            ensureSchema(conn);
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT name,uuid,gen,ip,verified,expires,nonce,signature "
                            + "FROM infrasound_bridge_tickets WHERE ticket_key=?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return false;
                    String nm = rs.getString("name");
                    String uu = rs.getString("uuid");
                    String gen = rs.getString("gen");
                    String tip = rs.getString("ip");
                    long va = rs.getLong("verified");
                    long ea = rs.getLong("expires");
                    String nonce = rs.getString("nonce");
                    String sig = rs.getString("signature");
                    boolean ok = !nm.isBlank() && nm.equalsIgnoreCase(name)
                            && ea >= System.currentTimeMillis()
                            && nonce != null && !nonce.isBlank()
                            && sig != null && !sig.isBlank();
                    if (ok && plugin.getConfig().getBoolean("bridge-verification.require-uuid-match", true))
                        ok = uu != null && uu.equalsIgnoreCase(uuid.toString());
                    if (ok && plugin.getConfig().getBoolean("bridge-verification.require-ip-match", true))
                        ok = tip != null && tip.equals(ip == null ? "" : ip);
                    if (ok) {
                        ok = MessageDigest.isEqual(
                                sig.getBytes(StandardCharsets.UTF_8),
                                sign(ticketPayload(nm, uu, gen, tip, va, ea, nonce))
                                        .getBytes(StandardCharsets.UTF_8));
                    }
                    if (ok && plugin.getConfig().getBoolean("bridge-verification.consume-on-success", true)) {
                        try (PreparedStatement d = conn.prepareStatement(
                                "DELETE FROM infrasound_bridge_tickets WHERE ticket_key=?")) {
                            d.setString(1, key);
                            d.executeUpdate();
                        }
                    } else if (!ok && ea < System.currentTimeMillis()) {
                        try (PreparedStatement d = conn.prepareStatement(
                                "DELETE FROM infrasound_bridge_tickets WHERE ticket_key=?")) {
                            d.setString(1, key);
                            d.executeUpdate();
                        }
                    }
                    return ok;
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Bridge DB ticket consume failed: " + e.getMessage());
            return false;
        }
    }

    private void ensureSchema(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS infrasound_bridge_tickets ("
                    + "ticket_key VARCHAR(200) PRIMARY KEY,"
                    + "name VARCHAR(64),"
                    + "uuid VARCHAR(36),"
                    + "gen TEXT,"
                    + "ip VARCHAR(64),"
                    + "verified BIGINT,"
                    + "expires BIGINT,"
                    + "nonce VARCHAR(64),"
                    + "signature TEXT)");
            st.executeUpdate("DELETE FROM infrasound_bridge_tickets WHERE expires < "
                    + System.currentTimeMillis());
        }
    }

    private Connection openBridgeDb() throws SQLException {
        String type = plugin.getConfig().getString("storage.type", "yaml").toLowerCase(Locale.ROOT);
        if ("mysql".equals(type) || "mariadb".equals(type)) {
            String url = plugin.getConfig().getString("storage.mysql.jdbc-url", "");
            if (url.isBlank()) {
                url = "jdbc:mysql://" + plugin.getConfig().getString("storage.mysql.host", "localhost")
                        + ":" + plugin.getConfig().getInt("storage.mysql.port", 3306)
                        + "/" + plugin.getConfig().getString("storage.mysql.database", "infrasoundauth")
                        + "?useSSL=false&characterEncoding=utf8";
            }
            return DriverManager.getConnection(url,
                    plugin.getConfig().getString("storage.mysql.username", "root"),
                    plugin.getConfig().getString("storage.mysql.password", ""));
        }
        File db = new File(plugin.getDataFolder(),
                plugin.getConfig().getString("storage.sqlite.file", "PlayerInfo/players.db"));
        File parent = db.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            plugin.getLogger().warning("Cannot create bridge SQLite parent.");
        }
        return DriverManager.getConnection("jdbc:sqlite:" + db.getAbsolutePath());
    }

    // ============ 辅助 ============
    private File bridgeFolder() {
        String dir = plugin.getConfig().getString("bridge-verification.directory", "InfrasoundAuthBridge");
        File f = new File(dir.isBlank() ? "InfrasoundAuthBridge" : dir);
        return f.isAbsolute() ? f : new File(plugin.getDataFolder(), dir);
    }

    private String safe(String name) {
        return (name == null ? "unknown" : name.toLowerCase(Locale.ROOT)).replaceAll("[^a-z0-9_.-]", "_");
    }

    private String ticketKey(String name, UUID uuid) {
        return safe(name) + "-" + uuid;
    }

    private String ticketPayload(String name, String uuid, String gen, String ip,
                                 long a, long b, String nonce) {
        return name.toLowerCase(Locale.ROOT) + '\n' + uuid.toLowerCase(Locale.ROOT) + '\n'
                + gen + '\n' + ip + '\n' + a + '\n' + b + '\n' + nonce;
    }

    private String rememberPayload(String name, String uuid, boolean on,
                                   String ip, long until, long updated) {
        return name.toLowerCase(Locale.ROOT) + '\n' + uuid.toLowerCase(Locale.ROOT) + '\n'
                + on + '\n' + (ip == null ? "" : ip) + '\n' + until + '\n' + updated;
    }

    private String sign(String payload) {
        String secret = plugin.getConfig().getString("bridge-verification.secret", "");
        if (secret.isBlank() || "change-me".equalsIgnoreCase(secret)) {
            plugin.getLogger().warning("bridge-verification.secret empty; bridge disabled.");
            return "";
        }
        try {
            Mac mac = Mac.getInstance(ALGO);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGO));
            return Base64.getEncoder().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            plugin.getLogger().warning("Bridge sign failed: " + e.getMessage());
            return "";
        }
    }
}