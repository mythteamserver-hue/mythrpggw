package tw.goomyth.mythrpggw.rpg;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** Persistent RPG profile: level, xp, class, attribute points and allocation. */
public final class PlayerProfile {
    private final UUID uuid;
    private int level;
    private long xp;
    private String classId;
    private int attributePoints;
    private final Map<AttributeType, Integer> allocated = new EnumMap<>(AttributeType.class);
    private long lastClassChangeMillis;

    public PlayerProfile(UUID uuid, int level, long xp, String classId) {
        this.uuid = uuid;
        this.level = Math.max(1, level);
        this.xp = Math.max(0, xp);
        this.classId = classId == null || classId.isBlank() ? "novice" : classId;
    }

    /** Adds xp; returns how many levels were gained. */
    public int addXp(long amount, XpCurve curve) {
        if (amount <= 0) return 0;
        xp += amount;
        int gained = 0;
        while (level < curve.maxLevel() && xp >= curve.xpForNextLevel(level)) {
            xp -= curve.xpForNextLevel(level);
            level++;
            gained++;
        }
        if (level >= curve.maxLevel()) xp = 0;
        return gained;
    }

    /** Spends attribute points; returns false when not enough points. */
    public boolean allocate(AttributeType type, int amount) {
        if (amount <= 0 || attributePoints < amount) return false;
        attributePoints -= amount;
        allocated.merge(type, amount, Integer::sum);
        return true;
    }

    /** Refunds every allocated point (class change / stat reset). */
    public void refundAllocation() {
        attributePoints += allocated.values().stream().mapToInt(Integer::intValue).sum();
        allocated.clear();
    }

    public UUID uuid() { return uuid; }
    public int level() { return level; }
    public long xp() { return xp; }
    public String classId() { return classId; }
    public void setClassId(String classId) { this.classId = classId; }
    public int attributePoints() { return attributePoints; }
    public void addAttributePoints(int amount) { attributePoints = Math.max(0, attributePoints + amount); }
    public void setAttributePoints(int amount) { attributePoints = Math.max(0, amount); }
    public int allocated(AttributeType type) { return allocated.getOrDefault(type, 0); }
    public Map<AttributeType, Integer> allocated() { return Map.copyOf(allocated); }
    public void setAllocated(AttributeType type, int amount) {
        if (amount > 0) allocated.put(type, amount); else allocated.remove(type);
    }
    public long lastClassChangeMillis() { return lastClassChangeMillis; }
    public void setLastClassChangeMillis(long millis) { lastClassChangeMillis = millis; }
}
