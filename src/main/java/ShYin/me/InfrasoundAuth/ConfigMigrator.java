package ShYin.me.InfrasoundAuth;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public final class ConfigMigrator {
    private ConfigMigrator() {}

    public static void migrate(InfrasoundAuth plugin) {
        File target = new File(plugin.getDataFolder(), "config.yml");
        if (!target.exists()) return;
        try (InputStream in = plugin.getResource("config.yml")) {
            if (in == null) return;
            YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            YamlConfiguration cur = YamlConfiguration.loadConfiguration(target);
            int added = copyMissing(def, cur);
            if (added > 0) {
                Files.copy(target.toPath(),
                        new File(target.getParent(), target.getName() + ".bak-" + System.currentTimeMillis()).toPath(),
                        StandardCopyOption.COPY_ATTRIBUTES);
                cur.save(target);
                plugin.reloadConfig();
                plugin.getLogger().info("config.yml migrated with " + added + " new option(s).");
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Config migration skipped: " + e.getMessage());
        }
    }

    private static int copyMissing(ConfigurationSection def, ConfigurationSection cur) {
        int n = 0;
        for (String k : def.getKeys(false)) {
            if (def.isConfigurationSection(k)) {
                if (!cur.contains(k)) cur.createSection(k);
                ConfigurationSection d = def.getConfigurationSection(k);
                ConfigurationSection c = cur.getConfigurationSection(k);
                if (d != null && c != null) n += copyMissing(d, c);
            } else if (!cur.contains(k)) {
                cur.set(k, def.get(k));
                n++;
            }
        }
        return n;
    }
}