package ShYin.me.InfrasoundAuth;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.UUID;

public class AuthService {

    private final InfrasoundAuth plugin;
    private final PlayerDataRepository data;
    private final Messages messages;
    private final SessionManager sessions;

    public AuthService(InfrasoundAuth plugin, PlayerDataRepository data, Messages messages, SessionManager sessions) {
        this.plugin = plugin; this.data = data; this.messages = messages; this.sessions = sessions;
    }

    // ---------- 注册 ----------
    public void register(Player p, String[] args) {
        if (data.getByName(p.getName()) != null) {
            messages.send(p, "already-registered", "&aAlready registered. Use /login.");
            return;
        }
        if (args.length < 2) { messages.send(p, "register-usage", "&cUsage: /register <password> <confirm>"); return; }
        if (!args[0].equals(args[1])) { messages.send(p, "register-mismatch", "&cPasswords do not match."); return; }

        if (rejectIfInvalid(p, args[0])) return; // 优化点：正向语义
        finishRegister(p, args[0]);
    }

    public void finishRegister(Player p, String password) {
        if (rejectIfInvalid(p, password)) return;

        PlayerRecord r = data.getOrCreate(p.getName());
        r.gameName = p.getName();
        r.generatedUuid = UUID.randomUUID().toString();
        r.registeredAt = Messages.nowStore();
        r.lastLoginAt = r.registeredAt;
        r.lastVerifiedAt = r.registeredAt;
        r.lastIp = addr(p);
        String[] hs = PasswordHasher.hash(password);
        r.passwordHash = hs[0]; r.passwordSalt = hs[1];
        data.put(r); data.save();
        sessions.remove(p.getUniqueId());
        messages.send(p, "register-success", "&aRegistration complete. UUID: %uuid%", "%uuid%", r.generatedUuid);
        logSecurity("register", p, "");
        messages.sendList(p, "state-messages.verification-success.messages");
        messages.sendList(p, "custom-messages.after-register.messages");
        beginTransfer(p);
    }

    // ---------- 登录 ----------
    public void login(Player p, String[] args) {
        if (sessions.isVerified(p.getUniqueId())) { messages.send(p, "already-logged-in", "&aAlready logged in."); return; }
        PlayerRecord r = data.getByName(p.getName());
        if (r == null) { messages.send(p, "not-registered", "&cNot registered. Use /register."); return; }
        if (isLocked(p, r)) { showLocked(p); return; }
        if (args.length < 1) { messages.send(p, "login-usage", "&cUsage: /login <password>"); return; }
        verifyLogin(p, args[0]);
    }

    public void verifyLogin(Player p, String password) {
        PlayerRecord r = data.getByName(p.getName());
        if (r == null) { messages.send(p, "not-registered", "&cNot registered."); return; }
        if (isLocked(p, r)) { showLocked(p); return; }
        if (PasswordHasher.verify(password, r.passwordSalt, r.passwordHash)) {
            String prev = Messages.formatStored(r.lastLoginAt);
            String ip = addr(p);
            if (r.lastIp != null && !r.lastIp.isBlank() && !r.lastIp.equals(ip)) {
                messages.send(p, "suspicious-login",
                        "&eNew login from &6%ip%&e.", "%ip%", ip);
                logSecurity("suspicious-login", p, "ip=" + ip);
            }
            r.lastIp = ip;
            r.lastLoginAt = Messages.nowStore();
            r.lastVerifiedAt = r.lastLoginAt;
            r.lockedUntil = 0;
            plugin.remember().touch(p, r);
            data.put(r); data.save();
            sessions.remove(p.getUniqueId());
            if (prev == null || prev.isBlank())
                messages.send(p, "first-login", "&aWelcome, %player%.", "%player%", p.getName());
            else
                messages.send(p, "welcome-back", "&aWelcome back, %player%. Last: %time%", "%time%", prev);
            messages.sendList(p, "state-messages.verification-success.messages");
            messages.sendList(p, "custom-messages.after-login.messages");
            logSecurity("login-success", p, "ip=" + ip);
            beginTransfer(p);
            return;
        }
        SessionManager.Session s = sessions.getOrCreate(p.getUniqueId(), SessionManager.Mode.LOGIN_PASSWORD);
        s.failedAttempts++;
        int max = plugin.getConfig().getInt("max-login-attempts", 8);
        if (s.failedAttempts >= max) {
            s.failedAttempts = 0;
            long until = System.currentTimeMillis() + plugin.getConfig().getInt("login-lock-minutes", 3) * 60_000L;
            s.lockedUntil = until;
            r.lockedUntil = until;
            data.put(r); data.save();
            messages.send(p, "login-locked", "&cToo many failures. Locked.");
            logSecurity("login-locked", p, "ip=" + addr(p));
            showLocked(p);
        } else {
            messages.send(p, "password-wrong", "&cWrong password. Left: %left%",
                    "%left%", String.valueOf(max - s.failedAttempts));
            logSecurity("login-failed", p, "left=" + (max - s.failedAttempts));
        }
    }

    // ---------- 改密 ----------
    public void changePassword(Player p, String[] args) {
        PlayerRecord r = data.getByName(p.getName());
        if (r == null) { messages.send(p, "not-registered", "&cNot registered."); return; }
        if (isLocked(p, r)) { showLocked(p); return; }
        if (!sessions.isVerified(p.getUniqueId())) {
            messages.send(p, "change-password-login-required", "&cLogin before changing password.");
            return;
        }
        if (args.length < 2) { messages.send(p, "changepwd-usage", "&cUsage: /changepwd <old> <new>"); return; }
        if (!PasswordHasher.verify(args[0], r.passwordSalt, r.passwordHash)) {
            messages.send(p, "password-wrong", "&cWrong password.");
            logSecurity("changepwd-failed", p, "wrong old");
            return;
        }
        if (args[0].equals(args[1])) { messages.send(p, "password-same", "&cNew must differ."); return; }

        if (rejectIfInvalid(p, args[1])) return; // 优化点：正向语义

        String[] hs = PasswordHasher.hash(args[1]);
        r.passwordHash = hs[0]; r.passwordSalt = hs[1];
        r.lastIp = addr(p);
        data.put(r); data.save();
        messages.send(p, "password-changed", "&aPassword changed.");
        logSecurity("password-changed", p, "");
    }

    // ---------- 密码校验 ----------
    /**
     * 检查密码是否合规。若不合规，发送提示并返回 true；若合规，返回 false。
     */
    public boolean rejectIfInvalid(Player p, String password) {
        int min = plugin.getConfig().getInt("password-min-length", 3);
        if (password.length() < min) {
            messages.send(p, "password-too-short", "&cToo short (min %min%).", "%min%", String.valueOf(min));
            return true;
        }
        var c = plugin.getConfig();
        if (c.getBoolean("password-strength.require-uppercase", false) && password.chars().noneMatch(Character::isUpperCase)) {
            messages.send(p, "password-require-uppercase", "&cNeed an uppercase letter."); return true;
        }
        if (c.getBoolean("password-strength.require-lowercase", false) && password.chars().noneMatch(Character::isLowerCase)) {
            messages.send(p, "password-require-lowercase", "&cNeed a lowercase letter."); return true;
        }
        if (c.getBoolean("password-strength.require-number", false) && password.chars().noneMatch(Character::isDigit)) {
            messages.send(p, "password-require-number", "&cNeed a digit."); return true;
        }
        if (c.getBoolean("password-strength.require-symbol", false) && password.chars().allMatch(Character::isLetterOrDigit)) {
            messages.send(p, "password-require-symbol", "&cNeed a symbol."); return true;
        }
        return false;
    }

    // ---------- 状态 ----------
    public boolean isLocked(Player p, PlayerRecord r) { return sessions.isLocked(p.getUniqueId(), r); }

    public void showLocked(Player p) {
        long sec = sessions.remainingLockSeconds(p.getUniqueId(), data.getByName(p.getName()));
        messages.title(p,
                messages.render(p, "locked-title", "&cLogin locked"),
                messages.render(p, "locked-subtitle", "&7Wait %seconds% s", "%seconds%", String.valueOf(sec)),
                0, 60, 0);
    }

    public void showGatePrompt(Player p) {
        if (!p.isOnline() || sessions.isVerified(p.getUniqueId()) || sessions.isTransferring(p.getUniqueId())) return;
        SessionManager.Session s = sessions.get(p.getUniqueId());
        if (isLocked(p, data.getByName(p.getName()))) { showLocked(p); return; }
        String title, sub;
        if (s == null) {
            title = messages.render(p, "welcome-title", "Infrasound Server");
            sub = data.getByName(p.getName()) == null
                    ? messages.render(p, "welcome-register-subtitle", "/register to register")
                    : messages.render(p, "welcome-login-subtitle", "/login to login");
        } else {
            title = switch (s.mode) {
                case REGISTER_PASSWORD -> messages.render(p, "title-register-password", "Set password");
                case LOGIN_PASSWORD -> messages.render(p, "title-login-password", "Logging in");
                case CHANGE_PASSWORD -> messages.render(p, "title-change-password", "New password");
            };
            sub = switch (s.mode) {
                case REGISTER_PASSWORD -> messages.render(p, "subtitle-register-password",
                        "At least %min% chars.", "%min%",
                        String.valueOf(plugin.getConfig().getInt("password-min-length", 3)));
                case LOGIN_PASSWORD -> messages.render(p, "subtitle-login-password", "Enter password.");
                case CHANGE_PASSWORD -> messages.render(p, "subtitle-change-password", "Enter new password.");
            };
        }
        messages.title(p, title, sub, 0, 60, 0);
    }

    // ---------- 传服流程 ----------
    public void beginTransfer(Player p) {
        UUID id = p.getUniqueId();
        sessions.markTransferring(id);
        int seconds = Math.max(1, plugin.getConfig().getInt("post-login-countdown-seconds", 0));
        String target = plugin.transfer().targetName();
        new BukkitRunnable() {
            int left = seconds;
            @Override public void run() {
                if (!p.isOnline()) { sessions.clearTransferring(id); cancel(); return; }
                if (left <= 0) { sessions.clearTransferring(id); authenticateNow(p); cancel(); return; }
                String t = messages.render(p, "transfer-title", "&aVerified");
                String s = messages.render(p, "transfer-subtitle", "&7Teleporting to %target% in %seconds% s.",
                        "%seconds%", String.valueOf(left), "%target%", target);
                messages.title(p, t, s, 0, 20, 0);
                left--;
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    public void authenticateNow(Player p) {
        sessions.markVerified(p.getUniqueId());
        plugin.loginWorld().showAll(p);
        broadcastJoin(p);
        plugin.bridge().issueTicket(p);
        plugin.transfer().transfer(p);
    }

    public void broadcastJoin(Player p) {
        String msg = plugin.getConfig().getString("custom-messages.join-message", "");
        if (msg.isBlank()) return;
        Bukkit.getServer().broadcast(Text.component(messages.applyPlaceholders(p, msg)));
    }

    // ---------- 会话处理 ----------
    public void handleSessionInput(Player p, String input) {
        SessionManager.Session s = sessions.get(p.getUniqueId());
        if (s == null) return;
        switch (s.mode) {
            case REGISTER_PASSWORD -> finishRegister(p, input);
            case LOGIN_PASSWORD -> verifyLogin(p, input);
            case CHANGE_PASSWORD -> {
                if (s.oldPassword == null) {
                    PlayerRecord r = data.getByName(p.getName());
                    if (r == null || !PasswordHasher.verify(input, r.passwordSalt, r.passwordHash)) {
                        messages.send(p, "password-wrong", "&cWrong password.");
                        sessions.remove(p.getUniqueId());
                        return;
                    }
                    s.oldPassword = input;
                    messages.send(p, "input-new-password", "&7Enter new password.");
                    showGatePrompt(p);
                } else {
                    if (rejectIfInvalid(p, input)) return; // 优化点：正向语义

                    PlayerRecord r = data.getByName(p.getName());
                    if (r == null) { sessions.remove(p.getUniqueId()); return; }
                    String[] hs = PasswordHasher.hash(input);
                    r.passwordHash = hs[0]; r.passwordSalt = hs[1];
                    r.lastIp = addr(p);
                    data.put(r); data.save();
                    sessions.remove(p.getUniqueId());
                    messages.send(p, "password-changed", "&aPassword changed.");
                    showGatePrompt(p);
                }
            }
        }
    }

    // ---------- 内部 ----------
    private void logSecurity(String action, Player p, String extra) {
        if (!plugin.getConfig().getBoolean("security-log.enabled", true)) return;
        String line = Messages.nowStore() + " action=" + action + " player=" + p.getName()
                + " ip=" + addr(p) + (extra.isBlank() ? "" : " " + extra) + System.lineSeparator();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                java.nio.file.Files.writeString(
                        new java.io.File(plugin.getDataFolder(), "logs/security.log").toPath(),
                        line, java.nio.charset.StandardCharsets.UTF_8,
                        java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            } catch (java.io.IOException ignored) {}
        });
    }

    public static String addr(Player p) {
        return p.getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
    }
}