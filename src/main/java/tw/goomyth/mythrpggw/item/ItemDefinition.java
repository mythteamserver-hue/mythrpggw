package tw.goomyth.mythrpggw.item;

import org.bukkit.Material;
import tw.goomyth.mythrpggw.rpg.AttributeType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** A custom equipment definition from items.yml; attributes are config-editable. */
public record ItemDefinition(String id, String displayName, Material material, Rarity rarity,
                             int requiredLevel, Map<AttributeType, Double> attributes,
                             Map<String, Integer> enchants, String setId, List<String> lore) {
    public ItemDefinition {
        Map<AttributeType, Double> copy = new EnumMap<>(AttributeType.class);
        if (attributes != null) copy.putAll(attributes);
        attributes = Map.copyOf(copy);
        enchants = enchants == null ? Map.of() : Map.copyOf(enchants);
        lore = lore == null ? List.of() : List.copyOf(lore);
    }
}
