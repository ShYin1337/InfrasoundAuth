package ShYin.me.InfrasoundAuth;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerDataRepository {

    private final InfrasoundAuth plugin;
    private final Map<String, PlayerRecord> records = new ConcurrentHashMap<>();
    private DataStore store;

    public PlayerDataRepository(InfrasoundAuth plugin) { this.plugin = plugin; }

    public void init() {
        String type = plugin.getConfig().getString("storage.type", "yaml").toLowerCase(Locale.ROOT);
        store = switch (type) {
            case "sqlite", "mysql", "mariadb" -> new SqlDataStore(plugin);
            default -> new YamlDataStore(plugin);
        };
        store.load(records);
    }

    public void save() { if (store != null) store.save(records); }

    public PlayerRecord getByName(String name) {
        return name == null ? null : records.get(name.toLowerCase(Locale.ROOT));
    }

    public PlayerRecord getOrCreate(String name) {
        return records.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> {
            PlayerRecord r = new PlayerRecord();
            r.gameName = name;
            return r;
        });
    }

    public void put(PlayerRecord r) {
        if (r != null && r.gameName != null) records.put(r.gameName.toLowerCase(Locale.ROOT), r);
    }

}