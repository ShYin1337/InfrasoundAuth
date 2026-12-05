package ShYin.me.InfrasoundAuth;

import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Random;

public class EndPortalTpCover implements Listener {

    private final JavaPlugin plugin;
    private final Random random = new Random();

    public EndPortalTpCover(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPortal(PlayerPortalEvent event) {
        Location from = event.getFrom(), to = event.getTo();
        if (from.getWorld().getEnvironment() != World.Environment.THE_END) return;
        if (to.getWorld() == null) return;
        String main = plugin.getConfig().getString("main-world", "world");
        if (!to.getWorld().getName().equals(main)) return;
        World w = to.getWorld();
        Location spawn = w.getSpawnLocation();
        Integer r = w.getGameRuleValue(GameRule.SPAWN_RADIUS);
        int radius = r == null ? 0 : Math.max(0, r);
        int x = spawn.getBlockX() + random.nextInt(2 * radius + 1) - radius;
        int z = spawn.getBlockZ() + random.nextInt(2 * radius + 1) - radius;
        Location safe = SafeLocationFinder.find(w, x, z);
        if (safe == null) safe = spawn.clone().add(0.5, 0, 0.5);
        event.setTo(safe);
    }
}