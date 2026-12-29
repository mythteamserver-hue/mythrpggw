package tw.goomyth.mythrpggw.rpg;

/** RPG attributes players grow through class growth and allocated points. */
public enum AttributeType {
    STRENGTH("力量", "str"),
    AGILITY("敏捷", "agi"),
    INTELLIGENCE("智力", "int"),
    VITALITY("體力", "vit");

    private final String displayName;
    private final String shortId;

    AttributeType(String displayName, String shortId) {
        this.displayName = displayName;
        this.shortId = shortId;
    }

    public String displayName() { return displayName; }
    public String id() { return name().toLowerCase(); }

    public static AttributeType parse(String raw) {
        if (raw == null) return null;
        String value = raw.trim().toLowerCase();
        for (AttributeType type : values()) {
            if (type.id().equals(value) || type.shortId.equals(value)
                    || type.displayName.equals(raw.trim())) return type;
        }
        return null;
    }
}
