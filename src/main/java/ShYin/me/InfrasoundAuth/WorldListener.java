package ShYin.me.InfrasoundAuth;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;

public class WorldListener implements Listener {

    private final InfrasoundAuth plugin;
    public WorldListener(InfrasoundAuth plugin) { this.plugin = plugin; }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (plugin.loginWorld().isInLogin(p)) {
            if (!plugin.sessions().isVerified(p.getUniqueId())) {
                plugin.snapshots().capture(p);
                plugin.loginWorld().preparePlayer(p);
            }
            return;
        }
        if (!plugin.sessions().isVerified(p.getUniqueId())) {
            plugin.snapshots().restore(p);
            p.kick(Component.text(plugin.messages().renderRequired(p, "unverified-kick",
                    "&cVerification incomplete.")));
        } else {
            plugin.loginWorld().showAll(p);
        }
    }
}