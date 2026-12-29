package tw.goomyth.mythrpggw.rpg;

/** Experience curve: xp needed to go from {@code level} to {@code level + 1}. */
public final class XpCurve {
    private final double base;
    private final double exponent;
    private final int maxLevel;

    public XpCurve(double base, double exponent, int maxLevel) {
        this.base = base;
        this.exponent = exponent;
        this.maxLevel = Math.max(1, maxLevel);
    }

    public long xpForNextLevel(int level) {
        if (level >= maxLevel) return Long.MAX_VALUE;
        return Math.max(1L, Math.round(base * Math.pow(Math.max(1, level), exponent)));
    }

    public int maxLevel() {
        return maxLevel;
    }
}
