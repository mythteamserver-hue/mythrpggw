package tw.goomyth.mythrpggw.item;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;
import tw.goomyth.mythrpggw.rpg.AttributeType;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Custom equipment engine. Attributes come from items.yml (Chinese comments,
 * reloadable) and can also be edited per-item in game with /myth item setattr.
 * Equipped items feed their attributes into the RPG stat calculation.
 */
public final class ItemManager {
    private final MythRpgGwPlugin plugin;
    private final NamespacedKey itemIdKey;
    private final NamespacedKey attributesKey;
    private final Map<String, ItemDefinition> items = new LinkedHashMap<>();
    private final Map<String, String> setNames = new LinkedHashMap<>();
    private final Map<String, Map<Integer, Map<AttributeType, Double>>> setBonuses = new LinkedHashMap<>();

    public ItemManager(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
        this.itemIdKey = new NamespacedKey(plugin, "item_id");
        this.attributesKey = new NamespacedKey(plugin, "item_attributes");
    }

    public void reload() {
        items.clear();
        setNames.clear();
        setBonuses.clear();
        File file = new File(plugin.getDataFolder(), "items.yml");
        if (!file.isFile()) plugin.saveResource("items.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("items");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection section = root.getConfigurationSection(id);
                if (section == null) continue;
                Material material = Material.matchMaterial(section.getString("material", ""));
                if (material == null) {
                    plugin.getLogger().warning("Item " + id + " has unknown material, skipped");
                    continue;
                }
                Map<String, Integer> enchants = new HashMap<>();
                ConfigurationSection enchantSection = section.getConfigurationSection("enchants");
                if (enchantSection != null) {
                    for (String name : enchantSection.getKeys(false)) {
                        enchants.put(name, enchantSection.getInt(name));
                    }
                }
                items.put(id.toLowerCase(), new ItemDefinition(
                        id.toLowerCase(),
                        section.getString("display-name", id),
                        material,
                        Rarity.parse(section.getString("rarity")),
                        section.getInt("required-level", 1),
                        attributes(section.getConfigurationSection("attributes")),
                        enchants,
                        section.getString("set"),
                        section.getStringList("lore")));
            }
        }
        ConfigurationSection sets = yaml.getConfigurationSection("sets");
        if (sets != null) {
            for (String setId : sets.getKeys(false)) {
                ConfigurationSection section = sets.getConfigurationSection(setId);
                if (section == null) continue;
                setNames.put(setId, section.getString("display-name", setId));
                Map<Integer, Map<AttributeType, Double>> bonuses = new TreeMap<>();
                ConfigurationSection bonusSection = section.getConfigurationSection("bonuses");
                if (bonusSection != null) {
                    for (String pieces : bonusSection.getKeys(false)) {
                        try {
                            bonuses.put(Integer.parseInt(pieces),
                                    attributes(bonusSection.getConfigurationSection(pieces)));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                setBonuses.put(setId, bonuses);
            }
        }
        plugin.getLogger().info("Loaded " + items.size() + " custom items, "
                + setNames.size() + " sets");
    }

    private Map<AttributeType, Double> attributes(ConfigurationSection section) {
        Map<AttributeType, Double> result = new EnumMap<>(AttributeType.class);
        if (section == null) return result;
        for (AttributeType type : AttributeType.values()) {
            if (section.contains(type.id())) result.put(type, section.getDouble(type.id()));
        }
        return result;
    }

    public Map<String, ItemDefinition> all() {
        return Map.copyOf(items);
    }

    public ItemDefinition get(String id) {
        return id == null ? null : items.get(id.toLowerCase());
    }

    /** Creates the physical item with rarity name, lore and stored attributes. */
    public ItemStack create(ItemDefinition definition) {
        ItemStack item = new ItemStack(definition.material());
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(itemIdKey, PersistentDataType.STRING, definition.id());
            meta.getPersistentDataContainer().set(attributesKey, PersistentDataType.STRING,
                    encodeAttributes(definition.attributes()));
            definition.enchants().forEach((name, level) -> {
                Enchantment enchantment = Registry.ENCHANTMENT.get(
                        NamespacedKey.minecraft(name.toLowerCase()));
                if (enchantment != null) meta.addEnchant(enchantment, level, true);
            });
            if (definition.rarity().ordinal() >= Rarity.LEGENDARY.ordinal()) {
                meta.setUnbreakable(true);
            }
        });
        refreshLore(item, definition, definition.attributes());
        return item;
    }

    private String encodeAttributes(Map<AttributeType, Double> attributes) {
        StringBuilder builder = new StringBuilder();
        attributes.forEach((type, value) -> {
            if (!builder.isEmpty()) builder.append(';');
            builder.append(type.id()).append('=').append(value);
        });
        return builder.toString();
    }

    /** Attributes stored on a physical item (empty for non-custom items). */
    public Map<AttributeType, Double> attributesOf(ItemStack item) {
        Map<AttributeType, Double> result = new EnumMap<>(AttributeType.class);
        if (item == null || !item.hasItemMeta()) return result;
        String encoded = item.getItemMeta().getPersistentDataContainer()
                .get(attributesKey, PersistentDataType.STRING);
        if (encoded == null || encoded.isBlank()) return result;
        for (String part : encoded.split(";")) {
            String[] pair = part.split("=", 2);
            if (pair.length != 2) continue;
            AttributeType type = AttributeType.parse(pair[0]);
            if (type == null) continue;
            try {
                result.put(type, Double.parseDouble(pair[1]));
            } catch (NumberFormatException ignored) {
            }
        }
        return result;
    }

    public ItemDefinition definitionOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer()
                .get(itemIdKey, PersistentDataType.STRING);
        return get(id);
    }

    /** Edits one attribute on a physical item in game; returns false if not custom. */
    public boolean setAttribute(ItemStack item, AttributeType type, double value) {
        ItemDefinition definition = definitionOf(item);
        if (definition == null) return false;
        Map<AttributeType, Double> attributes = new EnumMap<>(attributesOf(item));
        if (value == 0) attributes.remove(type); else attributes.put(type, value);
        item.editMeta(meta -> meta.getPersistentDataContainer()
                .set(attributesKey, PersistentDataType.STRING, encodeAttributes(attributes)));
        refreshLore(item, definition, attributes);
        return true;
    }

    private void refreshLore(ItemStack item, ItemDefinition definition,
                             Map<AttributeType, Double> attributes) {
        item.editMeta(meta -> {
            meta.displayName(Text.of(definition.rarity().colorCode() + definition.displayName()));
            List<Component> lore = new ArrayList<>();
            lore.add(Text.of(definition.rarity().colorCode() + "◆ "
                    + definition.rarity().displayName() + "裝備"));
            lore.add(Text.of("&7需求等級：" + definition.requiredLevel()));
            attributes.forEach((type, value) -> lore.add(Text.of(
                    (value >= 0 ? "&a" : "&c") + type.displayName() + " "
                            + (value >= 0 ? "+" : "") + format(value))));
            if (definition.setId() != null) {
                lore.add(Text.of("&d套裝：" + setNames.getOrDefault(
                        definition.setId(), definition.setId())));
            }
            definition.lore().forEach(line -> lore.add(Text.of("&8" + line)));
            meta.lore(lore);
        });
    }

    private String format(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value)
                : String.format("%.1f", value);
    }

    /**
     * Total equipment attribute bonus for a player: worn armor + both hands,
     * level-gated, plus set bonuses for matching pieces.
     */
    public Map<AttributeType, Double> equipmentBonus(Player player, int playerLevel) {
        Map<AttributeType, Double> total = new EnumMap<>(AttributeType.class);
        Map<String, Integer> setPieces = new HashMap<>();
        List<ItemStack> equipped = new ArrayList<>();
        equipped.add(player.getInventory().getItemInMainHand());
        equipped.add(player.getInventory().getItemInOffHand());
        for (ItemStack armor : player.getInventory().getArmorContents()) equipped.add(armor);
        for (ItemStack item : equipped) {
            ItemDefinition definition = definitionOf(item);
            if (definition == null || playerLevel < definition.requiredLevel()) continue;
            attributesOf(item).forEach((type, value) -> total.merge(type, value, Double::sum));
            if (definition.setId() != null) setPieces.merge(definition.setId(), 1, Integer::sum);
        }
        setPieces.forEach((setId, pieces) -> {
            Map<Integer, Map<AttributeType, Double>> bonuses = setBonuses.get(setId);
            if (bonuses == null) return;
            bonuses.forEach((required, bonus) -> {
                if (pieces >= required) {
                    bonus.forEach((type, value) -> total.merge(type, value, Double::sum));
                }
            });
        });
        return total;
    }
}
