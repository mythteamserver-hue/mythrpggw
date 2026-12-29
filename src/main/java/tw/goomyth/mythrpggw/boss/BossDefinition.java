package tw.goomyth.mythrpggw.boss;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.Map;

/** A boss definition from bosses.yml. */
public record BossDefinition(String id, String displayName, EntityType entityType,
                             double health, double damage, double speed, double scale,
                             Map<String, Material> equipment, long rewardXp,
                             Map<String, Integer> rewardKeys, String dropKeyCrateId,
                             String dropItemId, double dropItemChance) {
    public BossDefinition {
        equipment = equipment == null ? Map.of() : Map.copyOf(equipment);
        rewardKeys = rewardKeys == null ? Map.of() : Map.copyOf(rewardKeys);
    }
}
