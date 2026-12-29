package tw.goomyth.mythrpggw.rpg;

import org.bukkit.Material;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** A playable class: base attributes, per-level growth, mana and skills. */
public record ClassDefinition(String id, String displayName, String description, Material icon,
                              Map<AttributeType, Double> baseAttributes,
                              Map<AttributeType, Double> growthPerLevel,
                              double manaBase, List<SkillDefinition> skills) {
    public ClassDefinition {
        baseAttributes = copyOf(baseAttributes);
        growthPerLevel = copyOf(growthPerLevel);
        skills = skills == null ? List.of() : List.copyOf(skills);
    }

    private static Map<AttributeType, Double> copyOf(Map<AttributeType, Double> source) {
        Map<AttributeType, Double> copy = new EnumMap<>(AttributeType.class);
        if (source != null) copy.putAll(source);
        return Map.copyOf(copy);
    }

    /** Total attribute value for a profile before equipment bonuses. */
    public double attribute(PlayerProfile profile, AttributeType type) {
        double base = baseAttributes.getOrDefault(type, 10.0);
        double growth = growthPerLevel.getOrDefault(type, 0.0) * (profile.level() - 1);
        return base + growth + profile.allocated(type);
    }

    public double maxMana(PlayerProfile profile) {
        return manaBase + attribute(profile, AttributeType.INTELLIGENCE) * 2.0;
    }

    public SkillDefinition skill(String skillId) {
        if (skillId == null) return null;
        for (SkillDefinition skill : skills) {
            if (skill.id().equalsIgnoreCase(skillId)) return skill;
        }
        return null;
    }
}
