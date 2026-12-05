package ShYin.me.InfrasoundAuth;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

public class LoginWorldService {

    private final InfrasoundAuth plugin;

    public LoginWorldService(InfrasoundAuth plugin) { this.plugin = plugin; }

    public String name() {
        String c = plugin.getConfig().getString("login-world", "");
        return c.isBlank() ? "login_" + terrainType() : c.trim();
    }

    public String terrainType() {
        String t = plugin.getConfig().getString("login-world-generation.type", "").toLowerCase(Locale.ROOT);
        if (t.isBlank()) t = plugin.getConfig().getBoolean("login-world-settings.void-world", true) ? "void" : "normal";
        if ("superflat".equals(t) || "flatland".equals(t)) t = "flat";
        return (t.equals("flat") || t.equals("normal")) ? t : "void";
    }

    public void setupWorld() {
        if (Bukkit.getWorld(name()) != null) return;
        WorldCreator wc = new WorldCreator(name()).generateStructures(false);
        switch (terrainType()) {
            case "flat" -> wc.type(WorldType.FLAT);
            case "void" -> wc.generator(new VoidChunkGenerator());
        }
        Bukkit.createWorld(wc);
    }

    public void applyRules() {
        World w = Bukkit.getWorld(name());
        if (w == null) return;
        var c = plugin.getConfig();
        if (c.getBoolean("login-world-settings.disable-weather", true)) {
            w.setStorm(false); w.setThundering(false);
            w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        }
        if (c.getBoolean("login-world-settings.lock-time", true)) {
            w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
            w.setTime(c.getLong("login-world-settings.time", 13000L));
        }
        if (c.getBoolean("login-world-settings.disable-mob-spawn", true)) {
            w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            w.getLivingEntities().stream().filter(e -> e instanceof Monster).forEach(org.bukkit.entity.Entity::remove);
        }
    }

    public boolean isLoginWorld(World w) {
        return w != null && isLoginWorld(w.getName());
    }

    public boolean isLoginWorld(String worldName) {
        return worldName != null && worldName.equalsIgnoreCase(name());
    }

    public boolean isInLogin(Player p) { return isLoginWorld(p.getWorld()); }

    public void teleportToLogin(Player p) {
        World w = Bukkit.getWorld(name());
        if (w == null) w = Bukkit.getWorlds().getFirst();
        p.teleport(w.getSpawnLocation());
    }

    public void preparePlayer(Player p) {
        var c = plugin.getConfig();
        if (c.getBoolean("login-world-settings.isolate-state", true)) {
            p.setGameMode(loginGameMode());
            p.setAllowFlight(false); p.setFlying(false);
            if (c.getBoolean("login-world-settings.clear-inventory", true)) {
                p.getInventory().clear();
                p.getInventory().setArmorContents(new ItemStack[4]);
                p.getInventory().setExtraContents(new ItemStack[p.getInventory().getExtraContents().length]);
                p.getInventory().setHeldItemSlot(0);
            }
            if (c.getBoolean("login-world-settings.reset-exp", true)) {
                p.setExp(0F); p.setLevel(0); p.setTotalExperience(0);
            }
            if (c.getBoolean("login-world-settings.clear-effects", true)) {
                p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
            }
            if (c.getBoolean("login-world-settings.reset-health", true)) {
                AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
                p.setHealth(a != null ? a.getValue() : 20.0);
                p.setFoodLevel(20); p.setSaturation(20F); p.setExhaustion(0F); p.setFireTicks(0);
            }
            p.updateInventory();
        } else {
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(false); p.setFlying(false);
        }
        if (c.getBoolean("login-world-settings.hide-others", true)) hideOthers(p);
    }

    public GameMode loginGameMode() {
        try {
            return GameMode.valueOf(plugin.getConfig()
                    .getString("login-world-settings.game-mode", "ADVENTURE")
                    .trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) { return GameMode.ADVENTURE; }
    }

    public void hideOthers(Player p) {
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p)) continue;
            p.hidePlayer(plugin, o);
            o.hidePlayer(plugin, p);
        }
    }

    public void showAll(Player p) {
        for (Player o : Bukkit.getOnlinePlayers()) {
            p.showPlayer(plugin, o);
            o.showPlayer(plugin, p);
        }
    }

    /** 空生成器：所有阶段不做事即为虚空。 */
    public static class VoidChunkGenerator extends ChunkGenerator { }
}