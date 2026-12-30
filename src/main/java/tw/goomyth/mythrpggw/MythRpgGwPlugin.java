package tw.goomyth.mythrpggw;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import tw.goomyth.mythrpggw.boss.BossManager;
import tw.goomyth.mythrpggw.build.BuildManager;
import tw.goomyth.mythrpggw.item.ItemManager;
import tw.goomyth.mythrpggw.quest.QuestManager;
import tw.goomyth.mythrpggw.war.WarManager;
import tw.goomyth.mythrpggw.web.WebApiServer;
import tw.goomyth.mythrpggw.command.MythCommand;
import tw.goomyth.mythrpggw.crate.CrateDefinition;
import tw.goomyth.mythrpggw.crate.CrateGui;
import tw.goomyth.mythrpggw.crate.CrateManager;
import tw.goomyth.mythrpggw.crate.KeyStore;
import tw.goomyth.mythrpggw.crate.Reward;
import tw.goomyth.mythrpggw.rpg.AttributeType;
import tw.goomyth.mythrpggw.rpg.ClassDefinition;
import tw.goomyth.mythrpggw.rpg.ClassManager;
import tw.goomyth.mythrpggw.rpg.PlayerProfile;
import tw.goomyth.mythrpggw.rpg.ProfileStore;
import tw.goomyth.mythrpggw.rpg.SkillDefinition;
import tw.goomyth.mythrpggw.rpg.SkillEngine;
import tw.goomyth.mythrpggw.rpg.XpCurve;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * MythRpgGw: Goomyth's RPG core branch plugin.
 * Original crate system (weighted rewards, virtual + physical keys, GUI
 * animation) plus the RPG profile foundation GuildWars rewards build on.
 * Permission nodes are plain Bukkit nodes, so LuckPerms manages them as-is.
 */
public final class MythRpgGwPlugin extends JavaPlugin implements Listener {
    private final Random random = new Random();
    private final Map<UUID, CrateGui> opening = new HashMap<>();
    private CrateManager crates;
    private ClassManager classes;
    private SkillEngine skills;
    private BuildManager builds;
    private QuestManager quests;
    private BossManager bosses;
    private ItemManager items;
    private WarManager war;
    private tw.goomyth.mythrpggw.link.LinkManager link;
    private WebApiServer webApi;
    private KeyStore keys;
    private ProfileStore profiles;
    private YamlStore blocks;
    private XpCurve xpCurve;
    private NamespacedKey keyCrateId;
    private NamespacedKey skillItemId;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        crates = new CrateManager(this);
        crates.reload();
        classes = new ClassManager(this);
        classes.reload();
        keys = new KeyStore(new YamlStore(this, "keys.yml"));
        profiles = new ProfileStore(new YamlStore(this, "profiles.yml"));
        blocks = new YamlStore(this, "blocks.yml");
        skills = new SkillEngine(this);
        builds = new BuildManager(this);
        builds.reload();
        quests = new QuestManager(this);
        quests.reload();
        bosses = new BossManager(this);
        bosses.reload();
        items = new ItemManager(this);
        items.reload();
        war = new WarManager(this);
        link = new tw.goomyth.mythrpggw.link.LinkManager(this);
        tw.goomyth.mythrpggw.link.ShopSync shopSync = new tw.goomyth.mythrpggw.link.ShopSync(this);
        shopSync.start();
        getServer().getPluginManager().registerEvents(shopSync, this);
        webApi = new WebApiServer(this);
        webApi.start();
        xpCurve = readXpCurve();
        keyCrateId = new NamespacedKey(this, "crate_id");
        skillItemId = new NamespacedKey(this, "skill_id");
        MythCommand command = new MythCommand(this);
        getCommand("myth").setExecutor(command);
        getCommand("myth").setTabCompleter(command);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(quests, this);
        getServer().getPluginManager().registerEvents(bosses, this);
        getServer().getPluginManager().registerEvents(war, this);
        getLogger().info("MythRpgGw enabled: " + crates.all().size() + " crates, "
                + classes.all().size() + " classes, "
                + builds.all().size() + " build templates, "
                + quests.all().size() + " quests, "
                + bosses.all().size() + " bosses, "
                + items.all().size() + " custom items, guild war (max "
                + getConfig().getInt("war.max-guilds", 4) + " guilds) loaded");
    }

    @Override
    public void onDisable() {
        if (webApi != null) webApi.stop();
    }

    public void reloadAll() {
        reloadConfig();
        crates.reload();
        classes.reload();
        builds.reload();
        quests.reload();
        bosses.reload();
        items.reload();
        xpCurve = readXpCurve();
        if (webApi != null) {
            webApi.stop();
            webApi.start();
        }
    }

    private XpCurve readXpCurve() {
        return new XpCurve(
                getConfig().getDouble("rpg.xp-base", 100),
                getConfig().getDouble("rpg.xp-exponent", 1.5),
                getConfig().getInt("rpg.max-level", 100));
    }

    public CrateManager crates() { return crates; }
    public ClassManager classes() { return classes; }
    public SkillEngine skills() { return skills; }
    public BuildManager builds() { return builds; }
    public QuestManager quests() { return quests; }
    public BossManager bosses() { return bosses; }
    public ItemManager items() { return items; }
    public WarManager war() { return war; }
    public tw.goomyth.mythrpggw.link.LinkManager link() { return link; }
    public WebApiServer webApi() { return webApi; }

    /** Class attribute + equipment/set bonus, the value gameplay actually uses. */
    public double totalAttribute(Player player, AttributeType type) {
        PlayerProfile profile = profiles.get(player.getUniqueId());
        ClassDefinition definition = classes.of(profile);
        double base = definition == null ? 10 : definition.attribute(profile, type);
        return base + items.equipmentBonus(player, profile.level())
                .getOrDefault(type, 0.0);
    }
    public KeyStore keys() { return keys; }
    public ProfileStore profiles() { return profiles; }
    public XpCurve xpCurve() { return xpCurve; }

    /** Creates a physical key item tagged with its crate id. */
    public ItemStack physicalKey(CrateDefinition crate, int amount) {
        ItemStack item = new ItemStack(crate.keyMaterial(), amount);
        item.editMeta(meta -> {
            meta.displayName(Text.of(crate.keyName()));
            meta.lore(List.of(Text.of("&7右鍵點擊對應寶箱開啟"), Text.of("&8" + crate.id())));
            meta.getPersistentDataContainer().set(keyCrateId, PersistentDataType.STRING, crate.id());
        });
        return item;
    }

    private boolean consumePhysicalKey(Player player, CrateDefinition crate) {
        if (!getConfig().getBoolean("crate.physical-keys", true)) return false;
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir() || !hand.hasItemMeta()) return false;
        String tagged = hand.getItemMeta().getPersistentDataContainer()
                .get(keyCrateId, PersistentDataType.STRING);
        if (!crate.id().equals(tagged)) return false;
        hand.setAmount(hand.getAmount() - 1);
        return true;
    }

    /** Opens a crate for the player, consuming a physical key first, then a virtual one. */
    public void openCrate(Player player, CrateDefinition crate) {
        if (!player.hasPermission("mythrpggw.crate.open")
                && !player.hasPermission("mythrpggw.crate.open." + crate.id())) {
            player.sendMessage(Text.prefixed("&c你沒有開啟這個寶箱的權限。"));
            return;
        }
        if (opening.containsKey(player.getUniqueId())) {
            player.sendMessage(Text.prefixed("&e你正在開箱中，請稍候。"));
            return;
        }
        Reward result = crate.pick(random);
        if (result == null) {
            player.sendMessage(Text.prefixed("&c這個寶箱還沒有設定獎勵。"));
            return;
        }
        if (!consumePhysicalKey(player, crate) && !keys.consume(player.getUniqueId(), crate.id())) {
            player.sendMessage(Text.prefixed("&c你沒有 " + crate.keyName() + "&c。"));
            return;
        }
        CrateGui gui = new CrateGui(this, player, crate, result,
                reward -> grantReward(player, crate, reward));
        opening.put(player.getUniqueId(), gui);
        gui.start(Math.max(5, getConfig().getInt("crate.animation-steps", 24)));
    }

    private void grantReward(Player player, CrateDefinition crate, Reward reward) {
        opening.remove(player.getUniqueId());
        ItemStack rewardItem = CrateGui.rewardItem(reward);
        if (reward.rpgItemId() != null) {
            var definition = items.get(reward.rpgItemId());
            if (definition != null) rewardItem = items.create(definition);
        }
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(rewardItem);
        overflow.values().forEach(item ->
                player.getWorld().dropItemNaturally(player.getLocation(), item));
        for (String command : reward.commands()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    command.replace("%player%", player.getName()));
        }
        player.sendMessage(Text.prefixed("&a你從 " + crate.displayName()
                + " &a獲得了 " + reward.displayName() + "&a！"));
        if (reward.rpgXp() > 0) addXp(player, reward.rpgXp());
        if (reward.broadcast()) {
            Bukkit.broadcast(Text.prefixed("&6" + player.getName() + " &e從 "
                    + crate.displayName() + " &e開出了 " + reward.displayName() + "&e！"));
        }
        quests.onCrateOpen(player, crate.id());
    }

    /** Adds RPG xp and announces level-ups. Returns levels gained. */
    public int addXp(Player player, long amount) {
        PlayerProfile profile = profiles.get(player.getUniqueId());
        int gained = profile.addXp(amount, xpCurve);
        if (gained > 0) {
            int points = gained * Math.max(0, getConfig().getInt("rpg.attribute-points-per-level", 3));
            profile.addAttributePoints(points);
        }
        profiles.save(profile);
        player.sendMessage(Text.prefixed("&b+" + amount + " RPG 經驗 &7(等級 "
                + profile.level() + ")"));
        if (gained > 0) {
            player.sendMessage(Text.prefixed("&6升級！你現在是等級 " + profile.level()
                    + "，獲得屬性點（可用 " + profile.attributePoints()
                    + " 點，/myth rpg allocate <屬性>）。"));
            applyStats(player);
            skills.refillMana(player);
        }
        return gained;
    }

    /** Applies class/attribute bonuses as Bukkit attribute modifiers. */
    public void applyStats(Player player) {
        PlayerProfile profile = profiles.get(player.getUniqueId());
        ClassDefinition definition = classes.of(profile);
        if (definition == null) return;
        double vitality = totalAttribute(player, AttributeType.VITALITY);
        double strength = totalAttribute(player, AttributeType.STRENGTH);
        double agility = totalAttribute(player, AttributeType.AGILITY);
        setModifier(player, Attribute.MAX_HEALTH, "rpg_health", (vitality - 10) * 0.4);
        setModifier(player, Attribute.ATTACK_DAMAGE, "rpg_damage", (strength - 10) * 0.15);
        setModifier(player, Attribute.MOVEMENT_SPEED, "rpg_speed",
                Math.min(0.03, Math.max(-0.01, (agility - 10) * 0.0008)));
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null && player.getHealth() > maxHealth.getValue()) {
            player.setHealth(maxHealth.getValue());
        }
    }

    private void setModifier(Player player, Attribute attribute, String key, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        NamespacedKey namespacedKey = new NamespacedKey(this, key);
        instance.getModifiers().stream()
                .filter(modifier -> modifier.getKey().equals(namespacedKey))
                .toList().forEach(instance::removeModifier);
        if (Math.abs(amount) > 0.0001) {
            instance.addModifier(new AttributeModifier(
                    namespacedKey, amount, AttributeModifier.Operation.ADD_NUMBER));
        }
    }

    /** Chooses/changes class with a configurable cooldown; refunds allocated points. */
    public void chooseClass(Player player, ClassDefinition definition) {
        PlayerProfile profile = profiles.get(player.getUniqueId());
        if (definition.id().equals(profile.classId())) {
            player.sendMessage(Text.prefixed("&e你已經是 " + definition.displayName() + " &e了。"));
            return;
        }
        long cooldownHours = getConfig().getLong("rpg.class-change-cooldown-hours", 24);
        long elapsed = System.currentTimeMillis() - profile.lastClassChangeMillis();
        boolean firstChoice = "novice".equals(profile.classId())
                && profile.lastClassChangeMillis() == 0;
        if (!firstChoice && !player.hasPermission("mythrpggw.admin")
                && elapsed < cooldownHours * 3600_000L) {
            long remainHours = (cooldownHours * 3600_000L - elapsed + 3599_999) / 3600_000;
            player.sendMessage(Text.prefixed("&c轉職冷卻中，還要約 " + remainHours + " 小時。"));
            return;
        }
        profile.refundAllocation();
        profile.setClassId(definition.id());
        profile.setLastClassChangeMillis(System.currentTimeMillis());
        profiles.save(profile);
        applyStats(player);
        skills.refillMana(player);
        player.sendMessage(Text.prefixed("&a你成為了 " + definition.displayName()
                + "&a！屬性點已退還（可用 " + profile.attributePoints() + " 點）。"));
        definition.skills().stream()
                .filter(skill -> profile.level() >= skill.unlockLevel())
                .findFirst()
                .ifPresent(skill -> {
                    player.getInventory().addItem(skillItem(definition, skill));
                    player.sendMessage(Text.prefixed("&7已給你技能道具："
                            + skill.displayName() + " &7(右鍵施放)"));
                });
    }

    /** Skill item: right-click to cast the tagged skill. */
    public ItemStack skillItem(ClassDefinition definition, SkillDefinition skill) {
        ItemStack item = new ItemStack(definition.icon());
        item.editMeta(meta -> {
            meta.displayName(Text.of(skill.displayName() + " &7(技能)"));
            meta.lore(List.of(
                    Text.of("&7" + skill.description()),
                    Text.of("&9魔力 " + (int) skill.manaCost()
                            + " &8| &7冷卻 " + skill.cooldownSeconds() + " 秒"),
                    Text.of("&8" + skill.id())));
            meta.getPersistentDataContainer().set(skillItemId, PersistentDataType.STRING, skill.id());
        });
        return item;
    }

    /** Registers a block location as a clickable crate. */
    public void setCrateBlock(Block block, CrateDefinition crate) {
        blocks.data().set(blockKey(block.getLocation()), crate.id());
        blocks.save();
    }

    private String blockKey(Location location) {
        return location.getWorld().getName() + "," + location.getBlockX()
                + "," + location.getBlockY() + "," + location.getBlockZ();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        applyStats(player);
        skills.refillMana(player);
        player.getScheduler().runAtFixedRate(this, task -> {
            if (player.isOnline()) skills.regenTick(player);
        }, null, 20L, 20L);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if ((event.getAction() == Action.RIGHT_CLICK_AIR
                || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                && event.getHand() == EquipmentSlot.HAND
                && event.getItem() != null && event.getItem().hasItemMeta()) {
            String skillId = event.getItem().getItemMeta().getPersistentDataContainer()
                    .get(skillItemId, PersistentDataType.STRING);
            if (skillId != null) {
                event.setCancelled(true);
                skills.cast(event.getPlayer(), skillId);
                return;
            }
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND
                || event.getClickedBlock() == null) return;
        String crateId = blocks.data().getString(blockKey(event.getClickedBlock().getLocation()));
        if (crateId == null) return;
        CrateDefinition crate = crates.get(crateId);
        if (crate == null) return;
        event.setCancelled(true);
        openCrate(event.getPlayer(), crate);
    }

    @EventHandler
    public void onArmorChange(PlayerArmorChangeEvent event) {
        applyStats(event.getPlayer());
    }

    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        player.getScheduler().runDelayed(this, task -> applyStats(player), null, 1L);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof CrateGui) event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof CrateGui gui && !gui.isFinished()) {
            gui.finish();
        }
        if (event.getPlayer() instanceof Player player) applyStats(player);
    }
}
