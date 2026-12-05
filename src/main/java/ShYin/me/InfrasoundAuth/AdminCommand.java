package ShYin.me.InfrasoundAuth;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public class AdminCommand implements CommandExecutor {

    private final InfrasoundAuth plugin;
    public AdminCommand(InfrasoundAuth plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (sender instanceof Player p && !plugin.sessions().isVerified(p.getUniqueId())) {
            plugin.messages().send(p, "admin-login-required", "&cLogin first.");
            return true;
        }
        if (!sender.hasPermission("infrasoundauth.admin")) {
            sender.sendMessage(Text.color("&cNo permission."));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(Text.color("&e/infrasoundauth <reload|info|unlock|resetpwd>"));
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadConfig();
                ConfigMigrator.migrate(plugin);
                sender.sendMessage(Text.color("&aInfrasoundAuth reloaded."));
            }
            case "info" -> {
                if (args.length < 2) { sender.sendMessage(Text.color("&eUsage: info <player>")); return true; }
                PlayerRecord r = plugin.data().getByName(args[1]);
                if (r == null) { sender.sendMessage(Text.color("&cNot found.")); return true; }
                sender.sendMessage(Text.color("&dName: &f" + r.gameName));
                sender.sendMessage(Text.color("&7Registered: &e" + Messages.formatStored(r.registeredAt)));
                sender.sendMessage(Text.color("&7Last login: &e" + Messages.formatStored(r.lastLoginAt)));
                sender.sendMessage(Text.color("&7Last IP: &e" + r.lastIp));
                sender.sendMessage(Text.color("&7UUID: &e" + r.generatedUuid));
                sender.sendMessage(Text.color("&7Remember: &e" + r.rememberLogin));
            }
            case "unlock" -> {
                if (args.length < 2) { sender.sendMessage(Text.color("&eUsage: unlock <player>")); return true; }
                PlayerRecord r = plugin.data().getByName(args[1]);
                if (r == null) { sender.sendMessage(Text.color("&cNot found.")); return true; }
                r.lockedUntil = 0;
                plugin.data().put(r); plugin.data().save();
                sender.sendMessage(Text.color("&aUnlocked " + r.gameName));
            }
            case "resetpwd" -> {
                if (args.length < 3) { sender.sendMessage(Text.color("&eUsage: resetpwd <player> <newpwd>")); return true; }
                PlayerRecord r = plugin.data().getByName(args[1]);
                if (r == null) { sender.sendMessage(Text.color("&cNot found.")); return true; }
                int min = plugin.getConfig().getInt("password-min-length", 3);
                if (args[2].length() < min) { sender.sendMessage(Text.color("&cPassword too short.")); return true; }
                String[] hs = PasswordHasher.hash(args[2]);
                r.passwordHash = hs[0]; r.passwordSalt = hs[1];
                r.lockedUntil = 0; r.rememberUntil = 0;
                plugin.data().put(r); plugin.data().save();
                sender.sendMessage(Text.color("&aPassword reset for " + r.gameName));
            }
            default -> sender.sendMessage(Text.color("&cUnknown sub-command."));
        }
        return true;
    }
}