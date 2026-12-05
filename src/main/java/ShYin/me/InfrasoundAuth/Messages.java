package ShYin.me.InfrasoundAuth;

import net.kyori.adventure.title.Title;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

public class Messages {

    public static final DateTimeFormatter STORE = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneId.systemDefault());
    public static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final InfrasoundAuth plugin;
    public Messages(InfrasoundAuth plugin) { this.plugin = plugin; }

    private FileConfiguration cfg() { return plugin.getConfig(); }

    public boolean toggle(String key) {
        return cfg().getBoolean("message-toggles." + key,
                cfg().getBoolean("message-toggles.default", true));
    }

    public String render(Player p, String key, String fallback, String... repl) {
        if (!toggle(key)) return "";
        String s = cfg().getString("messages." + key, fallback);
        for (int i = 0; i + 1 < repl.length; i += 2) s = s.replace(repl[i], repl[i + 1]);
        return Text.color(applyPlaceholders(p, s));
    }

    public String renderRequired(Player p, String key, String fallback, String... repl) {
        String s = render(p, key, fallback, repl);
        return s.isBlank() ? Text.color(fallback) : s;
    }

    public void send(Player p, String key, String fallback, String... repl) {
        String s = render(p, key, fallback, repl);
        if (!s.isBlank()) p.sendMessage(s);
    }

    public void sendList(Player p, String path) {
        String enabledPath = path.endsWith(".messages")
                ? path.substring(0, path.length() - 9) + ".enabled" : path + ".enabled";
        if (!cfg().getBoolean(enabledPath, false)) return;
        List<String> list = cfg().getStringList(path);
        for (String raw : list) p.sendMessage(Text.color(applyPlaceholders(p, raw)));
    }

    public void title(Player p, String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
        if ((title == null || title.isBlank()) && (subtitle == null || subtitle.isBlank())) return;
        p.showTitle(Title.title(
                Text.component(title == null ? "" : title),
                Text.component(subtitle == null ? "" : subtitle),
                Title.Times.times(
                        Duration.ofMillis(fadeInTicks * 50L),
                        Duration.ofMillis(stayTicks * 50L),
                        Duration.ofMillis(fadeOutTicks * 50L))));
    }

    public String applyPlaceholders(Player p, String text) {
        if (text == null) return "";
        return text.replace("%player%", p.getName())
                .replace("%server%", cfg().getString("server-name", "Infrasound Server"))
                .replace("%time%", DISPLAY.format(Instant.now()));
    }

    public static String formatStored(String stored) {
        if (stored == null || stored.isBlank()) return null;
        try { return DISPLAY.format(ZonedDateTime.parse(stored)); }
        catch (DateTimeParseException e) { return stored; }
    }

    public static long parseStoredMillis(String stored) {
        if (stored == null || stored.isBlank()) return 0L;
        try { return ZonedDateTime.parse(stored).toInstant().toEpochMilli(); }
        catch (DateTimeParseException e) { return 0L; }
    }

    public static String nowStore() { return STORE.format(Instant.now()); }
}