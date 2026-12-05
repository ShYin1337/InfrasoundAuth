package ShYin.me.InfrasoundAuth;

import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class LoginSnapshotManager {

    public static final class Snapshot {
        GameMode gameMode; boolean allowFlight, flying;
        ItemStack[] storage, armor, extra;
        int heldSlot;
        float exp; int level, totalExp;
        double health; int food; float saturation, exhaustion; int fireTicks;
        List<PotionEffect> effects = new ArrayList<>();

        Snapshot(Player p) {
            gameMode = p.getGameMode();
            allowFlight = p.getAllowFlight();
            flying = p.isFlying();
            storage = clone(p.getInventory().getStorageContents());
            armor = clone(p.getInventory().getArmorContents());
            extra = clone(p.getInventory().getExtraContents());
            heldSlot = p.getInventory().getHeldItemSlot();
            exp = p.getExp(); level = p.getLevel(); totalExp = p.getTotalExperience();
            health = p.getHealth(); food = p.getFoodLevel();
            saturation = p.getSaturation(); exhaustion = p.getExhaustion();
            fireTicks = p.getFireTicks();
            effects.addAll(p.getActivePotionEffects());
        }

        void restore(Player p) {
            p.setGameMode(gameMode);
            p.setAllowFlight(allowFlight);
            p.setFlying(allowFlight && flying);
            p.getInventory().setStorageContents(clone(storage));
            p.getInventory().setArmorContents(clone(armor));
            p.getInventory().setExtraContents(clone(extra));
            p.getInventory().setHeldItemSlot(heldSlot);
            p.setLevel(level); p.setExp(exp); p.setTotalExperience(totalExp);
            AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
            double max = a != null ? a.getValue() : 20.0;
            p.setHealth(Math.max(1.0, Math.min(health, max)));
            p.setFoodLevel(food); p.setSaturation(saturation); p.setExhaustion(exhaustion);
            p.setFireTicks(fireTicks);
            p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
            for (PotionEffect pe : effects) p.addPotionEffect(pe);
            p.updateInventory();
        }

        static ItemStack[] clone(ItemStack[] src) {
            ItemStack[] out = new ItemStack[src.length];
            for (int i = 0; i < src.length; i++) out[i] = src[i] == null ? null : src[i].clone();
            return out;
        }
    }

    private final InfrasoundAuth plugin;
    private final File folder;
    private final Map<UUID, Snapshot> cache = new ConcurrentHashMap<>();

    public LoginSnapshotManager(InfrasoundAuth plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "LoginSnapshots");
        if (!folder.exists() && !folder.mkdirs()) plugin.getLogger().warning("Cannot create LoginSnapshots/");
    }

    public void capture(Player p) {
        if (!plugin.getConfig().getBoolean("login-world-settings.isolate-state", true)) return;
        UUID id = p.getUniqueId();
        if (cache.containsKey(id) || file(id).exists()) return;
        Snapshot s = new Snapshot(p);
        cache.put(id, s);
        save(id, s);
    }

    public void restore(Player p) {
        UUID id = p.getUniqueId();
        Snapshot s = cache.remove(id);
        if (s == null) s = load(p);
        if (s == null) return;
        s.restore(p);
        delete(id);
    }

    public void discard(Player p) { cache.remove(p.getUniqueId()); delete(p.getUniqueId()); }

    public void rememberLastLocation(Player p, PlayerRecord r) {
        if (r == null) return;
        if (!plugin.getConfig().getBoolean("post-login-location.save-last-location", true)) return;
        if (plugin.loginWorld().isLoginWorld(p.getWorld())) return;
        var loc = p.getLocation();
        r.lastWorld = loc.getWorld().getName();
        r.lastX = loc.getX(); r.lastY = loc.getY(); r.lastZ = loc.getZ();
        r.lastYaw = loc.getYaw(); r.lastPitch = loc.getPitch();
    }

    private File file(UUID id) { return new File(folder, id + ".yml"); }

    private void save(UUID id, Snapshot s) {
        YamlConfiguration c = new YamlConfiguration();
        c.set("gameMode", s.gameMode.name());
        c.set("allowFlight", s.allowFlight);
        c.set("flying", s.flying);
        c.set("storage", s.storage);
        c.set("armor", s.armor);
        c.set("extra", s.extra);
        c.set("heldSlot", s.heldSlot);
        c.set("exp", s.exp); c.set("level", s.level); c.set("totalExp", s.totalExp);
        c.set("health", s.health); c.set("food", s.food);
        c.set("saturation", s.saturation); c.set("exhaustion", s.exhaustion);
        c.set("fireTicks", s.fireTicks);
        c.set("effects", s.effects.stream().map(PotionEffect::serialize).toList());
        try { c.save(file(id)); }
        catch (IOException e) { plugin.getLogger().warning("Snapshot save failed: " + e.getMessage()); }
    }

    private Snapshot load(Player p) {
        UUID id = p.getUniqueId();
        File f = file(id);
        if (!f.exists()) return null;
        try {
            YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
            Snapshot s = new Snapshot(p);
            s.gameMode = GameMode.valueOf(c.getString("gameMode", GameMode.SURVIVAL.name()));
            s.allowFlight = c.getBoolean("allowFlight");
            s.flying = c.getBoolean("flying");
            s.storage = toItems(c.getList("storage"));
            s.armor = toItems(c.getList("armor"));
            s.extra = toItems(c.getList("extra"));
            s.heldSlot = c.getInt("heldSlot");
            s.exp = (float) c.getDouble("exp");
            s.level = c.getInt("level");
            s.totalExp = c.getInt("totalExp");
            s.health = c.getDouble("health", 20.0);
            s.food = c.getInt("food", 20);
            s.saturation = (float) c.getDouble("saturation");
            s.exhaustion = (float) c.getDouble("exhaustion");
            s.fireTicks = c.getInt("fireTicks");
            s.effects.clear();
            List<?> eff = c.getList("effects");
            if (eff != null) {
                for (Object o : eff) {
                    if (o instanceof Map<?, ?> m) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> map = (Map<String, Object>) m;
                        s.effects.add(new PotionEffect(map));
                    }
                }
            }
            return s;
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Snapshot load failed: " + e.getMessage());
            return null;
        }
    }

    private ItemStack[] toItems(List<?> list) {
        if (list == null) return new ItemStack[0];
        ItemStack[] arr = new ItemStack[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Object o = list.get(i);
            arr[i] = o instanceof ItemStack is ? is : null;
        }
        return arr;
    }

    private void delete(UUID id) {
        File f = file(id);
        if (f.exists() && !f.delete()) plugin.getLogger().warning("Snapshot delete failed: " + f.getName());
    }
}