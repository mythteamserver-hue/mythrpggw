package tw.goomyth.mythrpggw.item;

/** Five equipment rarity tiers, colours matching the approved concept art. */
public enum Rarity {
    COMMON("普通", "&7"),
    RARE("稀有", "&9"),
    EPIC("史詩", "&5"),
    LEGENDARY("傳說", "&6"),
    MYTHIC("神話", "&4");

    private final String displayName;
    private final String colorCode;

    Rarity(String displayName, String colorCode) {
        this.displayName = displayName;
        this.colorCode = colorCode;
    }

    public String displayName() { return displayName; }
    public String colorCode() { return colorCode; }
    public String id() { return name().toLowerCase(); }

    public static Rarity parse(String raw) {
        if (raw == null) return COMMON;
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return COMMON;
        }
    }
}
