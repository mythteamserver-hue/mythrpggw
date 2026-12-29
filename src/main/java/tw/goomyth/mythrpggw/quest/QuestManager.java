package tw.goomyth.mythrpggw.quest;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;
import tw.goomyth.mythrpggw.YamlStore;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Quest engine: accept, track progress from gameplay events, pay rewards
 * (RPG xp, crate keys, commands) and enforce repeat cooldowns.
 */
public final class QuestManager implements Listener {
    private final MythRpgGwPlugin plugin;
    private final YamlStore store;
    private final Map<String, QuestDefinition> quests = new LinkedHashMap<>();

    public QuestManager(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
        this.store = new YamlStore(plugin, "quests-data.yml");
    }

    public void reload() {
        quests.clear();
        File file = new File(plugin.getDataFolder(), "quests.yml");
        if (!file.isFile()) plugin.saveResource("quests.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("quests");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) continue;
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
            quests.put(id.toLowerCase(), new QuestDefinition(
                    id.toLowerCase(),
                    section.getString("display-name", id),
                    section.getString("description", ""),
                    QuestDefinition.Type.parse(section.getString("type", "KILL_MOB")),
                    section.getString("target", ""),
                    section.getInt("amount", 1),
                    section.getInt("required-level", 1),
                    section.getLong("repeat-cooldown-hours", 0),
                    rewards == null ? 0 : rewards.getLong("rpg-xp", 0),
                    keys,
                    rewards == null ? List.of() : rewards.getStringList("commands")));
        }
        plugin.getLogger().info("Loaded " + quests.size() + " quests");
    }

    public Map<String, QuestDefinition> all() {
        return Map.copyOf(quests);
    }

    public QuestDefinition get(String id) {
        return id == null ? null : quests.get(id.toLowerCase());
    }

    // ---- player state ----

    private String base(Player player, String questId) {
        return player.getUniqueId() + "." + questId;
    }

    public boolean isActive(Player player, String questId) {
        return store.data().getBoolean(base(player, questId) + ".active", false);
    }

    public int progress(Player player, String questId) {
        return store.data().getInt(base(player, questId) + ".progress", 0);
    }

    public int activeCount(Player player) {
        ConfigurationSection section = store.data()
                .getConfigurationSection(player.getUniqueId().toString());
        if (section == null) return 0;
        int count = 0;
        for (String questId : section.getKeys(false)) {
            if (section.getBoolean(questId + ".active", false)) count++;
        }
        return count;
    }

    public void accept(Player player, QuestDefinition quest) {
        int level = plugin.profiles().get(player.getUniqueId()).level();
        if (level < quest.requiredLevel()) {
            player.sendMessage(Text.prefixed("&c需要等級 " + quest.requiredLevel()
                    + " 才能接這個任務（你目前 " + level + "）。"));
            return;
        }
        if (isActive(player, quest.id())) {
            player.sendMessage(Text.prefixed("&e你已經在進行這個任務了。"));
            return;
        }
        long lastCompleted = store.data().getLong(base(player, quest.id()) + ".last-completed", 0);
        long remaining = quest.cooldownRemainingHours(lastCompleted, System.currentTimeMillis());
        if (remaining == Long.MAX_VALUE) {
            player.sendMessage(Text.prefixed("&7這個任務已經完成過了。"));
            return;
        }
        if (remaining > 0) {
            player.sendMessage(Text.prefixed("&e任務冷卻中，還要約 " + remaining + " 小時。"));
            return;
        }
        int maxActive = plugin.getConfig().getInt("quest.max-active", 5);
        if (activeCount(player) >= maxActive) {
            player.sendMessage(Text.prefixed("&c同時進行的任務已達上限 " + maxActive + " 個。"));
            return;
        }
        store.data().set(base(player, quest.id()) + ".active", true);
        store.data().set(base(player, quest.id()) + ".progress", 0);
        store.save();
        player.sendMessage(Text.prefixed("&a接受任務 " + quest.displayName()
                + "&a：" + quest.description()));
    }

    public void abandon(Player player, QuestDefinition quest) {
        if (!isActive(player, quest.id())) {
            player.sendMessage(Text.prefixed("&7你沒有在進行這個任務。"));
            return;
        }
        store.data().set(base(player, quest.id()) + ".active", false);
        store.data().set(base(player, quest.id()) + ".progress", 0);
        store.save();
        player.sendMessage(Text.prefixed("&e已放棄任務 " + quest.displayName() + "&e。"));
    }

    // ---- progress events ----

    public void progress(Player player, QuestDefinition.Type type, String target) {
        for (QuestDefinition quest : quests.values()) {
            if (!quest.matches(type, target) || !isActive(player, quest.id())) continue;
            int next = progress(player, quest.id()) + 1;
            if (next >= quest.amount()) {
                complete(player, quest);
            } else {
                store.data().set(base(player, quest.id()) + ".progress", next);
                store.save();
                player.sendMessage(Text.prefixed("&7任務 " + quest.displayName()
                        + " &7進度 " + next + "/" + quest.amount()));
            }
        }
    }

    private void complete(Player player, QuestDefinition quest) {
        String base = base(player, quest.id());
        store.data().set(base + ".active", false);
        store.data().set(base + ".progress", 0);
        store.data().set(base + ".last-completed", System.currentTimeMillis());
        store.data().set(base + ".completed-count",
                store.data().getInt(base + ".completed-count", 0) + 1);
        store.save();
        player.sendMessage(Text.prefixed("&6任務完成：" + quest.displayName() + "&6！"));
        if (quest.rewardXp() > 0) plugin.addXp(player, quest.rewardXp());
        quest.rewardKeys().forEach((crateId, amount) -> {
            plugin.keys().add(player.getUniqueId(), crateId, amount);
            var crate = plugin.crates().get(crateId);
            player.sendMessage(Text.prefixed("&a獲得 "
                    + (crate == null ? crateId : crate.keyName()) + " &ax" + amount));
        });
        for (String command : quest.rewardCommands()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    command.replace("%player%", player.getName()));
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer != null) {
            progress(killer, QuestDefinition.Type.KILL_MOB, event.getEntityType().name());
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        progress(event.getPlayer(), QuestDefinition.Type.BREAK_BLOCK,
                event.getBlock().getType().name());
    }

    public void onCrateOpen(Player player, String crateId) {
        progress(player, QuestDefinition.Type.OPEN_CRATE, crateId);
    }

    public void onBuildComplete(Player player, String templateId) {
        progress(player, QuestDefinition.Type.BUILD, templateId);
    }

    public void onBossKill(Player player, String bossId) {
        progress(player, QuestDefinition.Type.KILL_BOSS, bossId);
    }

    /** Active quests with progress, for display. */
    public List<String> activeSummary(Player player) {
        List<String> lines = new ArrayList<>();
        for (QuestDefinition quest : quests.values()) {
            if (isActive(player, quest.id())) {
                lines.add(quest.displayName() + " &7" + progress(player, quest.id())
                        + "/" + quest.amount() + " - " + quest.description());
            }
        }
        return lines;
    }
}
