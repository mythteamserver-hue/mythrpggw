package tw.goomyth.mythrpggw.web;

/** Minimal JSON string escaping for the website status API. */
public final class Json {
    private Json() {
    }

    public static String quote(String raw) {
        if (raw == null) return "null";
        StringBuilder builder = new StringBuilder("\"");
        for (char c : raw.toCharArray()) {
            switch (c) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (c < 0x20) builder.append(String.format("\\u%04x", (int) c));
                    else builder.append(c);
                }
            }
        }
        return builder.append('"').toString();
    }
}
