package ShYin.me.InfrasoundAuth;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;
import java.util.logging.Level;

public class PlayerConnectionListener implements Listener {

    private final InfrasoundAuth plugin;
    public PlayerConnectionListener(InfrasoundAuth plugin) { this.plugin = plugin; }

    // ======================================================
    // 修复要点：
    // 1. 使用 Component 而非 String 设置 kick message，避免空串/编码导致客户端显示“无法连接”
    // 2. 覆盖所有阶段（长度、字符集、大小写冲突、backend 门票），对非 ASCII ID 同样给出明确原因
    // 3. 捕获异常，保证客户端一定收到非空消息
    // ======================================================
    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPreLogin(AsyncPlayerPreLoginEvent event) {
        try {
            handlePreLogin(event);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Pre-login failed for " + event.getName(), t);
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                    Text.component("&cLogin service error. Please retry."));
        }
    }

    private void handlePreLogin(AsyncPlayerPreLoginEvent event) {
        String name = event.getName();

        // 【修复】第一步：严格校验用户名格式。非标准字符会导致底层报错，必须立刻踢出！
        if (!name.matches("^[a-zA-Z0-9_]{3,16}$")) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                    Text.component("&cInvalid username. Only A-Z, a-z, 0-9, and _ are allowed (3-16 chars)."));
            return;
        }

        // 2) 与在线玩家大小写冲突
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.getName().equalsIgnoreCase(name)) continue;
            if (!online.getName().equals(name)) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                        Text.component("&cName conflict. Correct case: &e" + online.getName()));
            } else {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                        Text.component("&cYou are already online."));
            }
            return;
        }

        // 3) 与记录中大小写冲突
        PlayerRecord existing = plugin.data().getByName(name);
        if (existing != null && existing.gameName != null && !existing.gameName.equals(name)) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                    Text.component("&cName conflict. Correct case: &e" + existing.gameName));
            return;
        }

        // 4) backend 门票
        if (plugin.isBackendRole() && plugin.bridge().isEnabled()) {
            String ip = event.getAddress().getHostAddress();
            if (!plugin.bridge().consumeTicket(name, event.getUniqueId(), ip)) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                        Text.component("&cIdentity not verified. Please login first."));
                return;
            }
            plugin.sessions().markBackendPreVerified(event.getUniqueId());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.joinMessage(null);
        Player p = event.getPlayer();
        plugin.sessions().clearVerified(p.getUniqueId());
        plugin.sessions().clearTransferring(p.getUniqueId());

        if (plugin.isBackendRole()) { handleBackendJoin(p); return; }

        plugin.snapshots().restore(p);
        PlayerRecord r = plugin.data().getByName(p.getName());
        plugin.bridge().importRemember(p, r);
        plugin.snapshots().rememberLastLocation(p, r);
        plugin.snapshots().capture(p);
        plugin.loginWorld().teleportToLogin(p);
        plugin.loginWorld().preparePlayer(p);

        if (plugin.sessions().isLocked(p.getUniqueId(), r)) {
            plugin.messages().sendList(p, "state-messages.locked.messages");
            plugin.auth().showLocked(p);
        } else if (plugin.remember().canAutoLogin(p, r)) {
            plugin.remember().touch(p, r);
            plugin.messages().send(p, "remember-login-success", "&aAuto login succeeded.");
            plugin.auth().beginTransfer(p);
        } else if (r == null) {
            plugin.messages().sendList(p, "state-messages.first-enter.messages");
            plugin.messages().send(p, "register-help", "&7Use &e/register&7.");
        } else {
            plugin.messages().sendList(p, "state-messages.logging-in.messages");
            plugin.messages().send(p, "login-help", "&7Use &e/login&7.");
        }
        plugin.messages().sendList(p, "custom-messages.on-join.messages");
        plugin.auth().showGatePrompt(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        if (!plugin.sessions().isVerified(id)) {
            event.quitMessage(null);
        } else {
            String raw = plugin.getConfig().getString("custom-messages.quit-message", "");
            if (!raw.isBlank()) {
                event.quitMessage(Text.component(plugin.messages().applyPlaceholders(p, raw)));
            }
        }
        plugin.snapshots().restore(p);
        if (plugin.sessions().isVerified(id) && !plugin.sessions().isTransferring(id)) {
            plugin.snapshots().rememberLastLocation(p, plugin.data().getByName(p.getName()));
            plugin.data().save();
        }
        plugin.sessions().cleanup(id);
        plugin.loginWorld().showAll(p);
    }

    private void handleBackendJoin(Player p) {
        if (plugin.sessions().consumeBackendPreVerified(p.getUniqueId())) {
            plugin.sessions().markVerified(p.getUniqueId());
            plugin.loginWorld().showAll(p);
            return;
        }
        if (plugin.bridge().isEnabled()) {
            String ip = p.getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
            if (plugin.bridge().consumeTicket(p.getName(), p.getUniqueId(), ip)) {
                plugin.sessions().markVerified(p.getUniqueId());
                plugin.loginWorld().showAll(p);
                return;
            }
            p.kick(Component.text(plugin.messages().renderRequired(p, "backend-unverified-kick",
                    "&cIdentity not verified. Please login first.")));
            return;
        }
        PlayerRecord r = plugin.data().getByName(p.getName());
        long window = Math.max(1L, plugin.getConfig().getLong("multi-server.backend-verified-window-seconds", 300L)) * 1000L;
        if (r != null && Messages.parseStoredMillis(r.lastVerifiedAt) + window >= System.currentTimeMillis()) {
            plugin.sessions().markVerified(p.getUniqueId());
            plugin.loginWorld().showAll(p);
            return;
        }
        p.kick(Component.text(plugin.messages().renderRequired(p, "backend-unverified-kick",
                "&cIdentity not verified. Please login first.")));
    }
}