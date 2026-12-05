package ShYin.me.InfrasoundAuth;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Random;

public class TransferService {

    private static final String LEGACY = "BungeeCord";
    private static final String MODERN = "bungeecord:main";

    private final InfrasoundAuth plugin;
    private final Messages messages;
    private final Random random = new Random();

    public TransferService(InfrasoundAuth plugin, Messages messages) {
        this.plugin = plugin; this.messages = messages;
    }

    public boolean nativeEnabled() {
        return plugin.getConfig().getBoolean("multi-server.enabled", false)
                && isMode("native-transfer", "native", "transfer");
    }

    public boolean proxyEnabled() {
        return plugin.getConfig().getBoolean("multi-server.enabled", false)
                && isMode("proxy", "velocity", "bungee", "bungeecord");
    }

    public String targetName() {
        if (proxyEnabled()) {
            String t = plugin.getConfig().getString("multi-server.target-server", "");
            if (!t.isBlank()) return t;
        }
        if (nativeEnabled()) {
            String h = plugin.getConfig().getString("multi-server.native-transfer.host", "");
            int port = plugin.getConfig().getInt("multi-server.native-transfer.port", 25565);
            if (!h.isBlank()) return h + ":" + port;
        }
        return plugin.getConfig().getString("transfer-target-name", "Infrasound");
    }

    private boolean isMode(String... aliases) {
        String m = plugin.getConfig().getString("multi-server.transfer-mode", "local").toLowerCase(Locale.ROOT);
        for (String a : aliases) if (m.equals(a)) return true;
        return false;
    }

    public void transfer(Player p) {
        if (nativeEnabled()) nativeTransfer(p);
        else if (proxyEnabled()) proxyTransfer(p);
        else localTransfer(p);
    }

    private void nativeTransfer(Player p) {
        String host = plugin.getConfig().getString("multi-server.native-transfer.host", "");
        int port = plugin.getConfig().getInt("multi-server.native-transfer.port", 25565);
        if (host.isBlank() || port < 1 || port > 65535) { fallback(p); return; }
        try {
            plugin.snapshots().restore(p);
            p.getClass().getMethod("transfer", String.class, int.class).invoke(p, host, port);
            messages.send(p, "proxy-transfer-started", "&aConnecting to %server%.", "%server%", host + ":" + port);
        } catch (ReflectiveOperationException ex) { fallback(p); }
    }

    private void proxyTransfer(Player p) {
        String target = plugin.getConfig().getString("multi-server.target-server",
                plugin.getConfig().getString("transfer-target-name", "Infrasound"));
        if (target.isBlank()) { fallback(p); return; }
        String channel = normalizeChannel(plugin.getConfig().getString("multi-server.plugin-message-channel", LEGACY));
        try (ByteArrayOutputStream buf = new ByteArrayOutputStream();
             DataOutputStream out = new DataOutputStream(buf)) {
            out.writeUTF("Connect"); out.writeUTF(target);
            plugin.snapshots().restore(p);
            p.sendPluginMessage(plugin, channel, buf.toByteArray());
            messages.send(p, "proxy-transfer-started", "&aConnecting to %server%.", "%server%", target);
        } catch (IOException e) { fallback(p); }
    }

    private void localTransfer(Player p) {
        Location dest = resolveDestination(p);
        if (dest == null) {
            plugin.snapshots().restore(p);
            p.kick(Component.text(messages.renderRequired(p, "main-world-missing",
                    "&cMain world not found.")));
            return;
        }
        boolean restore = plugin.getConfig().getBoolean("post-login-location.save-last-location", true)
                && plugin.getConfig().getBoolean("login-world-settings.restore-snapshot", true);
        if (restore) plugin.snapshots().restore(p);
        else plugin.snapshots().discard(p);
        p.teleport(dest);
        runPostLogin(p);
    }

    private Location resolveDestination(Player p) {
        String mode = plugin.getConfig().getString("post-login-location.mode", "last-location");
        boolean enabled = plugin.getConfig().getBoolean("post-login-location.enabled", true);
        PlayerRecord r = plugin.data().getByName(p.getName());
        if (enabled && ("last-location".equalsIgnoreCase(mode) || "last".equalsIgnoreCase(mode))) {
            if (r != null && r.lastWorld != null && !r.lastWorld.isBlank()) {
                World w = Bukkit.getWorld(r.lastWorld);
                if (w != null) return new Location(w, r.lastX, r.lastY, r.lastZ, r.lastYaw, r.lastPitch);
            }
        }
        World world = Bukkit.getWorld(plugin.getConfig().getString("main-world", "world"));
        if (world == null) return null;
        Location spawn = world.getSpawnLocation();

        // 修复拆箱 NPE 风险
        Integer radiusObj = world.getGameRuleValue(org.bukkit.GameRule.SPAWN_RADIUS);
        int radius = radiusObj == null ? 0 : Math.max(0, radiusObj);

        int x = spawn.getBlockX() + random.nextInt(2 * radius + 1) - radius;
        int z = spawn.getBlockZ() + random.nextInt(2 * radius + 1) - radius;
        Location safe = SafeLocationFinder.find(world, x, z);
        if (safe == null) safe = SafeLocationFinder.find(world, spawn.getBlockX(), spawn.getBlockZ());
        return safe != null ? safe : spawn.clone().add(0.5, 0, 0.5);
    }

    private void runPostLogin(Player p) {
        if (!plugin.getConfig().getBoolean("post-login-commands.enabled", false)) return;
        var cmds = plugin.getConfig().getStringList("post-login-commands.commands");
        if (cmds.isEmpty()) return;
        boolean asPlayer = "player".equalsIgnoreCase(
                plugin.getConfig().getString("post-login-commands.executor", "console"));
        for (String raw : cmds) {
            if (raw == null || raw.isBlank()) continue;
            String c = messages.applyPlaceholders(p, raw).replace("%uuid%", p.getUniqueId().toString());
            if (c.startsWith("/")) c = c.substring(1);
            Bukkit.dispatchCommand(asPlayer ? p : Bukkit.getConsoleSender(), c);
        }
    }

    private void fallback(Player p) {
        if (plugin.getConfig().getBoolean("multi-server.fallback-to-local-world", true)) localTransfer(p);
        else p.kick(Component.text(messages.renderRequired(p, "proxy-transfer-failed",
                "&cTransfer failed.")));
    }

    private String normalizeChannel(String c) {
        if (c == null || c.isBlank()) return LEGACY;
        if ("velocity".equalsIgnoreCase(c)) return MODERN;
        return c;
    }
}