package ShYin.me.InfrasoundAuth;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public final class Text {
    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.legacySection();

    private Text() {}

    /** 将 & 颜色码转成 § 颜色码（供 String 消息使用）。 */
    public static String color(String s) {
        if (s == null || s.isEmpty()) return "";
        return SECTION.serialize(AMP.deserialize(s));
    }

    /** 将 & 颜色码转成 Component（供 Adventure API 使用）。 */
    public static Component component(String legacy) {
        return AMP.deserialize(legacy == null ? "" : legacy);
    }
}