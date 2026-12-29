package tw.goomyth.mythrpggw;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/** Legacy & color codes to Adventure components, without default italics. */
public final class Text {
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.legacyAmpersand();

    private Text() {
    }

    public static Component of(String raw) {
        if (raw == null) return Component.empty();
        return LEGACY.deserialize(raw).decoration(TextDecoration.ITALIC, false);
    }

    public static Component prefixed(String raw) {
        return of("&6[神話] &r" + raw);
    }
}
