package ShYin.me.InfrasoundAuth;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.Locale;

public class PlayerInteractionListener implements Listener {

    private final InfrasoundAuth plugin;
    public PlayerInteractionListener(InfrasoundAuth plugin) { this.plugin = plugin; }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (plugin.sessions().isVerified(p.getUniqueId())) return;
        if (!plugin.loginWorld().isInLogin(p)) return;
        if (!plugin.getConfig().getBoolean("login-world-settings.freeze-player", true)) return;
        Location from = e.getFrom(), to = e.getTo();
        if (from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()) {
            e.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(),
                    to.getYaw(), to.getPitch()));
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p
                && plugin.loginWorld().isInLogin(p)
                && plugin.getConfig().getBoolean("login-world-settings.invulnerable", true)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onCreatureSpawn(CreatureSpawnEvent e) {
        if (plugin.getConfig().getBoolean("login-world-settings.disable-mob-spawn", true)
                && e.getEntity() instanceof Monster
                && plugin.loginWorld().isLoginWorld(e.getLocation().getWorld())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (plugin.sessions().isVerified(p.getUniqueId())) return;
        String cmd = e.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
        if (plugin.loginWorld().isInLogin(p)
                && (cmd.equals("/register") || cmd.equals("/login") || cmd.equals("/changepwd"))) return;
        e.setCancelled(true);
        plugin.messages().send(p, "command-blocked",
                "&cOnly /register /login /changepwd allowed.");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        SessionManager.Session s = plugin.sessions().get(p.getUniqueId());
        if (!plugin.sessions().isVerified(p.getUniqueId()) || s != null) {
            e.setCancelled(true);
        }
        if (s == null) {
            if (!plugin.sessions().isVerified(p.getUniqueId())) {
                plugin.messages().send(p, "chat-blocked", "&cChat disabled before login.");
            }
            return;
        }
        String input = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        plugin.getServer().getScheduler().runTask(plugin,
                () -> plugin.auth().handleSessionInput(p, input));
    }
}