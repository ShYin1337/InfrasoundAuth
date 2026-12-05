package ShYin.me.InfrasoundAuth;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

/**
 * 经典末影珍珠机制：抛出时暂时清除 shooter，落地时再还原。
 *
 * 取消（直接移除珍珠）的范围被收窄为“与登录世界相关”的维度切换：
 * 从其他维度进入登录维度，或从登录维度前往其他维度。
 * 两个普通世界之间的跨维度切换属于正常玩法，珍珠照常生效。
 */
public class ClassicPearlMechanism implements Listener {

    private final InfrasoundAuth plugin;
    private final NamespacedKey uuidKey, worldKey;

    public ClassicPearlMechanism(InfrasoundAuth plugin) {
        this.plugin = plugin;
        this.uuidKey = new NamespacedKey(plugin, "pearl_shooter_uuid");
        this.worldKey = new NamespacedKey(plugin, "pearl_shooter_world");
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof EnderPearl pearl)) return;
        if (!(pearl.getShooter() instanceof Player shooter)) return;
        PersistentDataContainer c = pearl.getPersistentDataContainer();
        c.set(uuidKey, PersistentDataType.STRING, shooter.getUniqueId().toString());
        c.set(worldKey, PersistentDataType.STRING, shooter.getWorld().getName());
        pearl.setShooter(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof EnderPearl pearl)) return;
        PersistentDataContainer c = pearl.getPersistentDataContainer();
        if (!c.has(uuidKey, PersistentDataType.STRING)) return;
        String u = c.get(uuidKey, PersistentDataType.STRING);
        String w = c.get(worldKey, PersistentDataType.STRING);
        if (u == null || w == null) { pearl.remove(); return; }
        Player shooter;
        try {
            shooter = Bukkit.getPlayer(UUID.fromString(u));
        } catch (IllegalArgumentException ignored) {
            pearl.remove();
            return;
        }
        if (shooter == null || !shooter.isOnline()) { pearl.remove(); return; }

        LoginWorldService login = plugin.loginWorld();
        String currentWorld = shooter.getWorld().getName();
        String pearlWorld = pearl.getWorld().getName();

        // 玩家在珍珠飞行期间换过世界，且这些世界中有登录世界。
        boolean changedWorldInvolvingLogin = login.isLoginWorld(w) || login.isLoginWorld(currentWorld);
        // 珍珠落点与玩家当前所在世界分属“登录维度 / 其他维度”两侧。
        boolean crossesLoginBoundary = login.isLoginWorld(currentWorld) != login.isLoginWorld(pearlWorld);

        if ((changedWorldInvolvingLogin && !currentWorld.equalsIgnoreCase(w)) || crossesLoginBoundary) {
            pearl.remove();
            return;
        }
        pearl.setShooter(shooter);
    }
}
