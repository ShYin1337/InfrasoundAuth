package ShYin.me.InfrasoundAuth;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

class YamlDataStore implements DataStore {

    private final InfrasoundAuth plugin;
    private final File file;
    private final YamlConfiguration cfg;

    YamlDataStore(InfrasoundAuth plugin) {
        this.plugin = plugin;
        File dir = new File(plugin.getDataFolder(), "PlayerInfo");
        if (!dir.exists() && !dir.mkdirs()) plugin.getLogger().warning("Cannot create PlayerInfo/");
        this.file = new File(dir, "players.yml");
        this.cfg = YamlConfiguration.loadConfiguration(file);
    }

    @Override
    public void load(Map<String, PlayerRecord> out) {
        out.clear();
        ConfigurationSection sec = cfg.getConfigurationSection("players");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            String p = "players." + key + ".";
            PlayerRecord r = new PlayerRecord();
            // 完全按照老版本的字段名读取
            r.gameName         = cfg.getString(p + "gameName", key);
            r.passwordHash     = cfg.getString(p + "passwordHash", "");
            r.passwordSalt     = cfg.getString(p + "passwordSalt", "");
            r.registeredAt     = cfg.getString(p + "registeredAt", "");
            r.lastLoginAt      = cfg.getString(p + "lastLoginAt", "");
            r.lastVerifiedAt   = cfg.getString(p + "lastVerifiedAt", "");
            r.lastIp           = cfg.getString(p + "ip", "");
            r.generatedUuid    = cfg.getString(p + "generatedUuid", "");
            r.lockedUntil      = cfg.getLong(p + "lockedUntil", 0L);
            r.rememberLogin    = cfg.getBoolean(p + "rememberLogin", false);
            r.rememberIp       = cfg.getString(p + "rememberIp", "");
            r.rememberUntil    = cfg.getLong(p + "rememberUntil", 0L);
            r.lastWorld        = cfg.getString(p + "lastWorld", "");
            r.lastX            = cfg.getDouble(p + "lastX", 0);
            r.lastY            = cfg.getDouble(p + "lastY", 0);
            r.lastZ            = cfg.getDouble(p + "lastZ", 0);
            r.lastYaw          = (float) cfg.getDouble(p + "lastYaw", 0);
            r.lastPitch        = (float) cfg.getDouble(p + "lastPitch", 0);

            // 统一用小写作为 Map 的键，保证查询和防作弊校验正常
            out.put(key.toLowerCase(Locale.ROOT), r);
        }
    }

    @Override
    public void save(Map<String, PlayerRecord> in) {
        cfg.set("players", null);
        for (Map.Entry<String, PlayerRecord> e : in.entrySet()) {
            PlayerRecord r = e.getValue();
            String p = "players." + e.getKey() + ".";

            // 完全按照老版本的字段名保存
            cfg.set(p + "gameName", r.gameName);
            cfg.set(p + "passwordHash", r.passwordHash);
            cfg.set(p + "passwordSalt", r.passwordSalt);
            cfg.set(p + "registeredAt", r.registeredAt);
            cfg.set(p + "lastLoginAt", r.lastLoginAt);
            cfg.set(p + "lastVerifiedAt", r.lastVerifiedAt);
            cfg.set(p + "ip", r.lastIp);
            cfg.set(p + "generatedUuid", r.generatedUuid);
            cfg.set(p + "lockedUntil", r.lockedUntil);
            cfg.set(p + "rememberLogin", r.rememberLogin);
            cfg.set(p + "rememberIp", r.rememberIp);
            cfg.set(p + "rememberUntil", r.rememberUntil);
            cfg.set(p + "lastWorld", r.lastWorld);
            cfg.set(p + "lastX", r.lastX);
            cfg.set(p + "lastY", r.lastY);
            cfg.set(p + "lastZ", r.lastZ);
            cfg.set(p + "lastYaw", r.lastYaw);
            cfg.set(p + "lastPitch", r.lastPitch);
        }
        try { cfg.save(file); }
        catch (IOException ex) { plugin.getLogger().severe("Save players.yml failed: " + ex.getMessage()); }
    }
}