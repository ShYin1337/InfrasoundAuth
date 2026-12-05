package ShYin.me.InfrasoundAuth;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public class PlayerCommand implements CommandExecutor {

    private final InfrasoundAuth plugin;
    public PlayerCommand(InfrasoundAuth plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "register" -> plugin.auth().register(p, args);
            case "login" -> plugin.auth().login(p, args);
            case "changepwd" -> plugin.auth().changePassword(p, args);
            case "rememberlogin" -> remember(p, args);
            default -> { return false; }
        }
        return true;
    }

    private void remember(Player p, String[] args) {
        if (!plugin.sessions().isVerified(p.getUniqueId())) {
            plugin.messages().send(p, "remember-login-login-required", "&cLogin first.");
            return;
        }
        if (!plugin.remember().enabled()) {
            plugin.messages().send(p, "remember-login-disabled", "&cNot enabled.");
            return;
        }
        if (args.length != 1 || (!"on".equalsIgnoreCase(args[0]) && !"off".equalsIgnoreCase(args[0]))) {
            plugin.messages().send(p, "remember-login-usage", "&eUsage: /rememberlogin on|off");
            return;
        }
        boolean on = "on".equalsIgnoreCase(args[0]);
        plugin.remember().toggle(p, on);
        if (on) plugin.messages().send(p, "remember-login-enabled",
                "&aEnabled for %minutes% minutes.",
                "%minutes%", String.valueOf(plugin.getConfig().getInt("remember-session.expire-minutes", 1440)));
        else plugin.messages().send(p, "remember-login-disabled-player", "&aDisabled.");
    }
}