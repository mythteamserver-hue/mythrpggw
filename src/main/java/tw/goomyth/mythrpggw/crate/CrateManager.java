package tw.goomyth.mythrpggw.crate;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads crate definitions from crates.yml. */
public final class CrateManager {
    private final JavaPlugin plugin;
    private final Map<String, CrateDefinition> crates = new LinkedHashMap<>();

    public CrateManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        crates.clear();
        File file = new File(plugin.getDataFolder(), "crates.yml");
        if (!file.isFile()) plugin.saveResource("crates.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("crates");
        if (root == null) {
            plugin.getLogger().warning("crates.yml has no 'crates' section");
            return;
        }
        for (String crateId : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(crateId);
            if (section == null) continue;
            List<Reward> rewards = new ArrayList<>();
            for (Map<?, ?> raw : section.getMapList("rewards")) {
                Reward reward = parseReward(crateId, raw);
                if (reward != null) rewards.add(reward);
            }
            crates.put(crateId.toLowerCase(), new CrateDefinition(
                    crateId.toLowerCase(),
                    section.getString("display-name", crateId),
                    material(section.getString("key-material"), Material.TRIPWIRE_HOOK),
                    section.getString("key-name", crateId + " 鑰匙"),
                    rewards));
        }
        plugin.getLogger().info("Loaded " + crates.size() + " crates");
    }

    private Reward parseReward(String crateId, Map<?, ?> raw) {
        String id = string(raw.get("id"), "reward");
        Material material = material(string(raw.get("material"), null), null);
        if (material == null) {
            plugin.getLogger().warning("Crate " + crateId + " reward " + id + " has unknown material, skipped");
            return null;
        }
        List<String> commands = new ArrayList<>();
        if (raw.get("commands") instanceof List<?> list) {
            for (Object entry : list) commands.add(String.valueOf(entry));
        }
        return new Reward(id,
                string(raw.get("display-name"), id),
                material,
                number(raw.get("amount"), 1).intValue(),
                number(raw.get("weight"), 1).doubleValue(),
                number(raw.get("rpg-xp"), 0).longValue(),
                Boolean.TRUE.equals(raw.get("broadcast")),
                commands,
                string(raw.get("rpg-item"), null));
    }

    public CrateDefinition get(String crateId) {
        return crateId == null ? null : crates.get(crateId.toLowerCase());
    }

    public Map<String, CrateDefinition> all() {
        return Map.copyOf(crates);
    }

    private static Material material(String name, Material fallback) {
        if (name == null) return fallback;
        Material material = Material.matchMaterial(name.trim());
        return material == null ? fallback : material;
    }

    private static String string(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static Number number(Object value, Number fallback) {
        return value instanceof Number n ? n : fallback;
    }
}
