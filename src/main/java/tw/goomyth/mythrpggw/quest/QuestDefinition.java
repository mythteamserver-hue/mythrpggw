package tw.goomyth.mythrpggw.quest;

import java.util.List;
import java.util.Map;

/** A quest definition from quests.yml. */
public record QuestDefinition(String id, String displayName, String description,
                              Type type, String target, int amount, int requiredLevel,
                              long repeatCooldownHours, long rewardXp,
                              Map<String, Integer> rewardKeys, List<String> rewardCommands) {
    public enum Type {
        KILL_MOB, BREAK_BLOCK, OPEN_CRATE, BUILD, KILL_BOSS;

        public static Type parse(String raw) {
            try {
                return valueOf(raw.trim().toUpperCase());
            } catch (Exception e) {
                return KILL_MOB;
            }
        }
    }

    public QuestDefinition {
        amount = Math.max(1, amount);
        rewardKeys = rewardKeys == null ? Map.of() : Map.copyOf(rewardKeys);
        rewardCommands = rewardCommands == null ? List.of() : List.copyOf(rewardCommands);
    }

    public boolean matches(Type eventType, String eventTarget) {
        if (type != eventType) return false;
        return target == null || target.isBlank()
                || target.equalsIgnoreCase(eventTarget);
    }

    /** Hours left before a repeatable quest can be accepted again; 0 = ready. */
    public long cooldownRemainingHours(long lastCompletedMillis, long nowMillis) {
        if (lastCompletedMillis <= 0) return 0;
        if (repeatCooldownHours <= 0) return Long.MAX_VALUE;
        long readyAt = lastCompletedMillis + repeatCooldownHours * 3600_000L;
        if (nowMillis >= readyAt) return 0;
        return (readyAt - nowMillis + 3599_999) / 3600_000;
    }
}
