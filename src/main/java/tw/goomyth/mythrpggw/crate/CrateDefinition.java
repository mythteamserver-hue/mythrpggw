package tw.goomyth.mythrpggw.crate;

import org.bukkit.Material;

import java.util.List;
import java.util.Random;

/** A crate type with weighted rewards. */
public record CrateDefinition(String id, String displayName, Material keyMaterial,
                              String keyName, List<Reward> rewards) {
    public CrateDefinition {
        rewards = rewards == null ? List.of() : List.copyOf(rewards);
    }

    public double totalWeight() {
        return rewards.stream().mapToDouble(Reward::weight).sum();
    }

    /** Weighted random pick; returns null when the crate has no usable rewards. */
    public Reward pick(Random random) {
        double total = totalWeight();
        if (total <= 0) return null;
        double roll = random.nextDouble() * total;
        for (Reward reward : rewards) {
            roll -= reward.weight();
            if (roll < 0) return reward;
        }
        return rewards.get(rewards.size() - 1);
    }
}
