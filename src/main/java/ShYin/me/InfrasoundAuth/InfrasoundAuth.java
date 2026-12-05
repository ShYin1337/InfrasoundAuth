package ShYin.me.InfrasoundAuth;

import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class InfrasoundAuth extends JavaPlugin {

    // 提取为常量，避免魔法值
    private static final String[] PLAYER_COMMANDS = {
            "register", "login", "changepwd", "rememberlogin"
    };

    private PlayerDataRepository data;
    private Messages messages;
    private SessionManager sessions;
    private AuthService auth;
    private LoginWorldService loginWorld;
    private LoginSnapshotManager snapshots;
    private TransferService transfer;
    private BridgeVerificationService bridge;
    private RememberSessionService remember;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ConfigMigrator.migrate(this);

        data = new PlayerDataRepository(this); data.init();
        messages = new Messages(this);
        sessions = new SessionManager();
        auth = new AuthService(this, data, messages, sessions);
        loginWorld = new LoginWorldService(this);
        snapshots = new LoginSnapshotManager(this);
        transfer = new TransferService(this, messages);
        bridge = new BridgeVerificationService(this);
        remember = new RememberSessionService(this, data, bridge);

        loginWorld.setupWorld();
        loginWorld.applyRules();

        bindPlayerCommands();
        PluginCommand admin = getCommand("infrasoundauth");
        if (admin != null) admin.setExecutor(new AdminCommand(this));

        var pm = getServer().getPluginManager();
        pm.registerEvents(new PlayerConnectionListener(this), this);
        pm.registerEvents(new PlayerInteractionListener(this), this);
        pm.registerEvents(new WorldListener(this), this);

        if (getConfig().getBoolean("classic-pearl-mechanism.enabled", true)) {
            new ClassicPearlMechanism(this);
            getLogger().info("Classic pearl mechanism enabled.");
        }
        new EndPortalTpCover(this);

        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        getServer().getMessenger().registerOutgoingPluginChannel(this, "bungeecord:main");

        startTitleTask();
        startWorldRuleTask();
    }

    @Override
    public void onDisable() {
        for (Player p : getServer().getOnlinePlayers()) snapshots.restore(p);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        data.save();
    }

    // 方法改为无参，使用常量数组
    private void bindPlayerCommands() {
        PlayerCommand exec = new PlayerCommand(this);
        for (String name : PLAYER_COMMANDS) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) cmd.setExecutor(exec);
        }
    }

    private void startTitleTask() {
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : getServer().getOnlinePlayers()) {
                if (!sessions.isVerified(p.getUniqueId()) && loginWorld.isInLogin(p)) {
                    auth.showGatePrompt(p);
                }
            }
        }, 20L, 40L);
    }

    private void startWorldRuleTask() {
        getServer().getScheduler().runTaskTimer(this, loginWorld::applyRules, 40L, 200L);
    }

    public boolean isBackendRole() {
        return "backend".equalsIgnoreCase(getConfig().getString("multi-server.server-role", "standalone"));
    }

    // ---- getters ----
    public PlayerDataRepository data() { return data; }
    public Messages messages() { return messages; }
    public SessionManager sessions() { return sessions; }
    public AuthService auth() { return auth; }
    public LoginWorldService loginWorld() { return loginWorld; }
    public LoginSnapshotManager snapshots() { return snapshots; }
    public TransferService transfer() { return transfer; }
    public BridgeVerificationService bridge() { return bridge; }
    public RememberSessionService remember() { return remember; }
}