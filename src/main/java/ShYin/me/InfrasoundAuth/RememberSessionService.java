package ShYin.me.InfrasoundAuth;

import org.bukkit.entity.Player;

public class RememberSessionService {

    private final InfrasoundAuth plugin;
    private final PlayerDataRepository data;
    private final BridgeVerificationService bridge;

    public RememberSessionService(InfrasoundAuth plugin, PlayerDataRepository data, BridgeVerificationService bridge) {
        this.plugin = plugin;
        this.data = data;
        this.bridge = bridge;
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("remember-session.enabled", true);
    }

    public long ttlMillis() {
        return Math.max(1L, plugin.getConfig().getLong("remember-session.expire-minutes", 1440L)) * 60_000L;
    }

    public boolean canAutoLogin(Player p, PlayerRecord r) {
        if (!enabled() || r == null || !r.rememberLogin) return false;
        if (r.rememberUntil <= System.currentTimeMillis()) return false;
        String ip = addr(p);
        return r.rememberIp != null && r.rememberIp.equals(ip);
    }

    public void touch(Player p, PlayerRecord r) {
        if (!enabled() || r == null || !r.rememberLogin) return;
        r.rememberIp = addr(p);
        r.rememberUntil = System.currentTimeMillis() + ttlMillis();
        data.put(r);
        data.save();
    }

    public void toggle(Player p, boolean on) {
        PlayerRecord r = data.getByName(p.getName());
        long until = on ? System.currentTimeMillis() + ttlMillis() : 0L;
        String ip = on ? addr(p) : "";
        if (r != null) {
            r.rememberLogin = on;
            r.rememberIp = ip;
            r.rememberUntil = until;
            data.put(r); data.save();
        }
        bridge.publishRemember(p, on, ip, until);
    }

    private String addr(Player p) {
        return p.getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
    }
}