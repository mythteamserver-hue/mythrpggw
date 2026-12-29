package tw.goomyth.mythrpggw.boss;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;

import java.io.File;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Boss engine: spawn tagged bosses with boss bars, track damage
 * participants, and pay crate keys + RPG xp on death.
 */
public final class BossManager implements Listener {
    private final MythRpgGwPlugin plugin;
    private final NamespacedKey bossIdKey;
    private final Map<String, BossDefinition> bosses = new LinkedHashMap<>();
    private final Map<UUID, Instance> active = new HashMap<>();

    private static final class Instance {
        final BossDefinition definition;
        final BossBar bar;
        final Map<UUID, Double> damage = new HashMap<>();

        Instance(BossDefinition definition, BossBar bar) {
            this.definition = definition;
            this.bar = bar;
        }
    }

    public BossManager(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
        this.bossIdKey = new NamespacedKey(plugin, "boss_id");
    }

    public void reload() {
        bosses.clear();
        File file = new File(plugin.getDataFolder(), "bosses.yml");
        if (!file.isFile()) plugin.saveResource("bosses.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("bosses");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) continue;
            EntityType type;
            try {
                type = EntityType.valueOf(section.getString("entity", "IRON_GOLEM").toUpperCase());
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Boss " + id + " has unknown entity type, skipped");
                continue;
            }
            Map<String, Material> equipment = new HashMap<>();
            ConfigurationSection equip = section.getConfigurationSection("equipment");
            if (equip != null) {
                for (String slot : equip.getKeys(false)) {
                    Material material = Material.matchMaterial(equip.getString(slot, ""));
                    if (material != null) equipment.put(slot, material);
                }
            }
            ConfigurationSection rewards = section.getConfigurationSection("rewards");
            Map<String, Integer> keys = new LinkedHashMap<>();
            if (rewards != null) {
                ConfigurationSection keySection = rewards.getConfigurationSection("keys");
                if (keySection != null) {
                    for (String crateId : keySection.getKeys(false)) {
                        keys.put(crateId, keySection.getInt(crateId));
                    }
                }
            }
            bosses.put(id.toLowerCase(), new BossDefinition(
                    id.toLowerCase(),
                    section.getString("display-name", id),
                    type,
                    section.getDouble("health", 200),
                    section.getDouble("damage", 10),
                    section.getDouble("speed", 0.3),
                    section.getDouble("scale", 1.0),
                    equipment,
                    rewards == null ? 0 : rewards.getLong("rpg-xp", 0),
                    keys,
                    rewards == null ? null : rewards.getString("drop-key"),
                    rewards == null ? null : rewards.getString("drop-item"),
                    rewards == null ? 0 : rewards.getDouble("drop-item-chance", 0)));
        }
        plugin.getLogger().info("Loaded " + bosses.size() + " bosses");
    }

    public Map<String, BossDefinition> all() {
        return Map.copyOf(bosses);
    }

    public BossDefinition get(String id) {
        return id == null ? null : bosses.get(id.toLowerCase());
    }

    /** Spawns a boss at the location; returns the entity or null on failure. */
    public LivingEntity spawn(BossDefinition definition, Location location) {
        Entity entity = location.getWorld().spawnEntity(location, definition.entityType());
        if (!(entity instanceof LivingEntity boss)) {
            entity.remove();
            return null;
        }
        boss.customName(Text.of(definition.displayName()));
        boss.setCustomNameVisible(true);
        boss.setRemoveWhenFarAway(false);
        boss.setGlowing(true);
        boss.getPersistentDataContainer().set(bossIdKey, PersistentDataType.STRING, definition.id());
        setAttribute(boss, Attribute.MAX_HEALTH, definition.health());
        boss.setHealth(definition.health());
        setAttribute(boss, Attribute.ATTACK_DAMAGE, definition.damage());
        setAttribute(boss, Attribute.MOVEMENT_SPEED, definition.speed());
        setAttribute(boss, Attribute.SCALE, definition.scale());
        if (boss.getEquipment() != null) {
            definition.equipment().forEach((slot, material) -> {
                ItemStack item = new ItemStack(material);
                switch (slot.toLowerCase()) {
                    case "helmet" -> boss.getEquipment().setHelmet(item);
                    case "chestplate" -> boss.getEquipment().setChestplate(item);
                    case "leggings" -> boss.getEquipment().setLeggings(item);
                    case "boots" -> boss.getEquipment().setBoots(item);
                    case "weapon" -> boss.getEquipment().setItemInMainHand(item);
                    default -> { }
                }
            });
            boss.getEquipment().setHelmetDropChance(0);
            boss.getEquipment().setChestplateDropChance(0);
            boss.getEquipment().setItemInMainHandDropChance(0);
        }
        String plainName = LegacyComponentSerializer.legacyAmpersand()
                .deserialize(definition.displayName()).content();
        BossBar bar = Bukkit.createBossBar(plainName, BarColor.RED, BarStyle.SEGMENTED_10);
        bar.setProgress(1.0);
        active.put(boss.getUniqueId(), new Instance(definition, bar));
        Bukkit.broadcast(Text.prefixed("&cBoss " + definition.displayName()
                + " &c出現了！擊敗它可獲得寶箱鑰匙。"));
        return boss;
    }

    private void setAttribute(LivingEntity entity, Attribute attribute, double value) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    @EventHandler
    public void onDamage(EntityDamageByEntityEvent event) {
        Instance instance = active.get(event.getEntity().getUniqueId());
        if (instance == null) return;
        Player damager = resolvePlayer(event.getDamager());
        if (damager != null) {
            instance.damage.merge(damager.getUniqueId(), event.getFinalDamage(), Double::sum);
            instance.bar.addPlayer(damager);
        }
        if (event.getEntity() instanceof LivingEntity boss) {
            double max = boss.getAttribute(Attribute.MAX_HEALTH) == null
                    ? definitionHealth(instance) : boss.getAttribute(Attribute.MAX_HEALTH).getValue();
            double remaining = Math.max(0, boss.getHealth() - event.getFinalDamage());
            instance.bar.setProgress(Math.max(0, Math.min(1, remaining / max)));
        }
    }

    private double definitionHealth(Instance instance) {
        return instance.definition.health();
    }

    private Player resolvePlayer(Entity damager) {
        if (damager instanceof Player player) return player;
        if (damager instanceof Projectile projectile
                && projectile.getShooter() instanceof Player player) return player;
        return null;
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        Instance instance = active.remove(event.getEntity().getUniqueId());
        if (instance == null) return;
        instance.bar.removeAll();
        BossDefinition definition = instance.definition;
        Bukkit.broadcast(Text.prefixed("&6Boss " + definition.displayName() + " &6已被擊敗！"));

        // Top 3 damage dealers receive keys and quest progress.
        instance.damage.entrySet().stream()
                .sorted(Map.Entry.<UUID, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(3)
                .forEach(entry -> {
                    Player player = Bukkit.getPlayer(entry.getKey());
                    if (player == null) return;
                    definition.rewardKeys().forEach((crateId, amount) -> {
                        plugin.keys().add(player.getUniqueId(), crateId, amount);
                        var crate = plugin.crates().get(crateId);
                        player.sendMessage(Text.prefixed("&aBoss 獎勵："
                                + (crate == null ? crateId : crate.keyName()) + " &ax" + amount));
                    });
                    if (definition.rewardXp() > 0) plugin.addXp(player, definition.rewardXp());
                    plugin.quests().onBossKill(player, definition.id());
                });

        // Physical key drop at the death location.
        if (definition.dropKeyCrateId() != null) {
            var crate = plugin.crates().get(definition.dropKeyCrateId());
            if (crate != null) {
                event.getEntity().getWorld().dropItemNaturally(
                        event.getEntity().getLocation(), plugin.physicalKey(crate, 1));
            }
        }
        // Chance-based custom equipment drop.
        if (definition.dropItemId() != null
                && Math.random() < definition.dropItemChance()) {
            var item = plugin.items().get(definition.dropItemId());
            if (item != null) {
                event.getEntity().getWorld().dropItemNaturally(
                        event.getEntity().getLocation(), plugin.items().create(item));
                Bukkit.broadcast(Text.prefixed("&dBoss 掉落了 "
                        + item.rarity().colorCode() + item.displayName() + "&d！"));
            }
        }
    }
}
