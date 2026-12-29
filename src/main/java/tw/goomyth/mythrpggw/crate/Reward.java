package tw.goomyth.mythrpggw.crate;

import org.bukkit.Material;

import java.util.List;

/** One weighted crate reward. Original MythRpgGw design; configured in crates.yml. */
public record Reward(String id, String displayName, Material material, int amount,
                     double weight, long rpgXp, boolean broadcast, List<String> commands,
                     String rpgItemId) {
    public Reward {
        amount = Math.max(1, amount);
        weight = Math.max(0.0, weight);
        commands = commands == null ? List.of() : List.copyOf(commands);
    }

    public Reward(String id, String displayName, Material material, int amount,
                  double weight, long rpgXp, boolean broadcast, List<String> commands) {
        this(id, displayName, material, amount, weight, rpgXp, broadcast, commands, null);
    }
}
