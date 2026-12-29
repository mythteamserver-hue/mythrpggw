package tw.goomyth.mythrpggw.rpg;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads class definitions from classes.yml. */
public final class ClassManager {
    private final JavaPlugin plugin;
    private final Map<String, ClassDefinition> classes = new LinkedHashMap<>();

    public ClassManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        classes.clear();
        File file = new File(plugin.getDataFolder(), "classes.yml");
        if (!file.isFile()) plugin.saveResource("classes.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("classes");
        if (root == null) {
            plugin.getLogger().warning("classes.yml has no 'classes' section");
            return;
        }
        for (String classId : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(classId);
            if (section == null) continue;
            List<SkillDefinition> skills = new ArrayList<>();
            for (Map<?, ?> raw : section.getMapList("skills")) {
                skills.add(new SkillDefinition(
                        string(raw.get("id"), "skill"),
                        string(raw.get("display-name"), "技能"),
                        string(raw.get("description"), ""),
                        number(raw.get("unlock-level"), 1).intValue(),
                        number(raw.get("mana"), 0).doubleValue(),
                        number(raw.get("cooldown-seconds"), 0).longValue()));
            }
            classes.put(classId.toLowerCase(), new ClassDefinition(
                    classId.toLowerCase(),
                    section.getString("display-name", classId),
                    section.getString("description", ""),
                    material(section.getString("icon")),
                    attributes(section.getConfigurationSection("attributes")),
                    attributes(section.getConfigurationSection("growth")),
                    section.getDouble("mana-base", 50),
                    skills));
        }
        plugin.getLogger().info("Loaded " + classes.size() + " classes");
    }

    private Map<AttributeType, Double> attributes(ConfigurationSection section) {
        Map<AttributeType, Double> result = new EnumMap<>(AttributeType.class);
        if (section == null) return result;
        for (AttributeType type : AttributeType.values()) {
            if (section.contains(type.id())) result.put(type, section.getDouble(type.id()));
        }
        return result;
    }

    public ClassDefinition get(String classId) {
        return classId == null ? null : classes.get(classId.toLowerCase());
    }

    /** The player's class, falling back to novice when unknown. */
    public ClassDefinition of(PlayerProfile profile) {
        ClassDefinition definition = get(profile.classId());
        return definition != null ? definition : get("novice");
    }

    public Map<String, ClassDefinition> all() {
        return Map.copyOf(classes);
    }

    private static Material material(String name) {
        Material material = name == null ? null : Material.matchMaterial(name.trim());
        return material == null ? Material.BOOK : material;
    }

    private static String string(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static Number number(Object value, Number fallback) {
        return value instanceof Number n ? n : fallback;
    }
}
