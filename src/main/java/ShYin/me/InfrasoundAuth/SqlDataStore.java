package ShYin.me.InfrasoundAuth;

import java.io.File;
import java.sql.*;
import java.util.Locale;
import java.util.Map;

class SqlDataStore implements DataStore {

    private final InfrasoundAuth plugin;

    SqlDataStore(InfrasoundAuth plugin) { this.plugin = plugin; }

    private Connection open() throws SQLException {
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
            plugin.getLogger().warning("Failed to create SQLite database directory: " + parent.getAbsolutePath());
        }

        return DriverManager.getConnection("jdbc:sqlite:" + db.getAbsolutePath());
    }

    private void ensureSchema(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            // 列名完全使用老版本的命名方式
            st.executeUpdate("CREATE TABLE IF NOT EXISTS infrasound_players ("
                    + "name VARCHAR(64) PRIMARY KEY,"
                    + "game_name TEXT, password_hash TEXT, password_salt TEXT,"
                    + "registered_at TEXT, last_login_at TEXT, last_verified_at TEXT,"
                    + "ip TEXT, generated_uuid TEXT, locked_until BIGINT, remember_login BOOLEAN,"
                    + "remember_ip TEXT, remember_until BIGINT, last_world TEXT,"
                    + "last_x DOUBLE, last_y DOUBLE, last_z DOUBLE, last_yaw DOUBLE, last_pitch DOUBLE)");
        }
    }

    @Override
    public void load(Map<String, PlayerRecord> out) {
        out.clear();
        try (Connection c = open()) {
            ensureSchema(c);
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM infrasound_players")) {
                while (rs.next()) {
                    PlayerRecord r = new PlayerRecord();
                    r.gameName = rs.getString("game_name");
                    r.passwordHash = rs.getString("password_hash");
                    r.passwordSalt = rs.getString("password_salt");
                    r.registeredAt = rs.getString("registered_at");
                    r.lastLoginAt = rs.getString("last_login_at");
                    r.lastVerifiedAt = rs.getString("last_verified_at");
                    r.lastIp = rs.getString("ip");
                    r.generatedUuid = rs.getString("generated_uuid");
                    r.lockedUntil = rs.getLong("locked_until");
                    r.rememberLogin = rs.getBoolean("remember_login");
                    r.rememberIp = rs.getString("remember_ip");
                    r.rememberUntil = rs.getLong("remember_until");
                    r.lastWorld = rs.getString("last_world");
                    r.lastX = rs.getDouble("last_x");
                    r.lastY = rs.getDouble("last_y");
                    r.lastZ = rs.getDouble("last_z");
                    r.lastYaw = (float) rs.getDouble("last_yaw");
                    r.lastPitch = (float) rs.getDouble("last_pitch");
                    out.put(r.gameName.toLowerCase(Locale.ROOT), r);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().severe("Load DB failed: " + ex.getMessage());
        }
    }

    @SuppressWarnings("UnusedAssignment")
    @Override
    public void save(Map<String, PlayerRecord> in) {
        try (Connection c = open()) {
            ensureSchema(c);
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) { st.executeUpdate("DELETE FROM infrasound_players"); }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO infrasound_players VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
                for (PlayerRecord r : in.values()) {
                    int i = 1;
                    // 第一位主键使用小写名
                    ps.setString(i++, r.gameName.toLowerCase(Locale.ROOT));
                    // 后面的字段依次按照老列名对应
                    ps.setString(i++, r.gameName);
                    ps.setString(i++, r.passwordHash);
                    ps.setString(i++, r.passwordSalt);
                    ps.setString(i++, r.registeredAt);
                    ps.setString(i++, r.lastLoginAt);
                    ps.setString(i++, r.lastVerifiedAt);
                    ps.setString(i++, r.lastIp);
                    ps.setString(i++, r.generatedUuid);
                    ps.setLong(i++, r.lockedUntil);
                    ps.setBoolean(i++, r.rememberLogin);
                    ps.setString(i++, r.rememberIp);
                    ps.setLong(i++, r.rememberUntil);
                    ps.setString(i++, r.lastWorld);
                    ps.setDouble(i++, r.lastX);
                    ps.setDouble(i++, r.lastY);
                    ps.setDouble(i++, r.lastZ);
                    ps.setDouble(i++, r.lastYaw);
                    ps.setDouble(i++, r.lastPitch);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            c.commit();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Save DB failed: " + ex.getMessage());
        }
    }
}