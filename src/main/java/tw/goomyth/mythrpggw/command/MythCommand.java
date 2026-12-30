package tw.goomyth.mythrpggw.command;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;
import org.bukkit.inventory.ItemStack;
import tw.goomyth.mythrpggw.boss.BossDefinition;
import tw.goomyth.mythrpggw.item.ItemDefinition;
import tw.goomyth.mythrpggw.build.BuildTemplate;
import tw.goomyth.mythrpggw.quest.QuestDefinition;
import tw.goomyth.mythrpggw.crate.CrateDefinition;
import tw.goomyth.mythrpggw.crate.Reward;
import tw.goomyth.mythrpggw.rpg.AttributeType;
import tw.goomyth.mythrpggw.rpg.ClassDefinition;
import tw.goomyth.mythrpggw.rpg.PlayerProfile;
import tw.goomyth.mythrpggw.rpg.SkillDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** /myth crate|... and /myth rpg|... command tree. */
public final class MythCommand implements CommandExecutor, TabCompleter {
    private final MythRpgGwPlugin plugin;

    public MythCommand(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return help(sender);
        return switch (args[0].toLowerCase()) {
            case "crate" -> crate(sender, args);
            case "class" -> clazz(sender, args);
            case "skill" -> skill(sender, args);
            case "build" -> build(sender, args);
            case "quest" -> quest(sender, args);
            case "boss" -> boss(sender, args);
            case "item" -> item(sender, args);
            case "war" -> war(sender, args);
            case "link" -> link(sender, args);
            case "rpg" -> rpg(sender, args);
            case "reload" -> reload(sender);
            default -> help(sender);
        };
    }

    private boolean help(CommandSender sender) {
        sender.sendMessage(Text.prefixed("&e/myth crate list &7- 列出寶箱"));
        sender.sendMessage(Text.prefixed("&e/myth crate preview <寶箱> &7- 預覽獎勵"));
        sender.sendMessage(Text.prefixed("&e/myth crate open <寶箱> &7- 開箱"));
        sender.sendMessage(Text.prefixed("&e/myth crate keys &7- 查看鑰匙"));
        sender.sendMessage(Text.prefixed("&e/myth class list|choose <職業> &7- 查看／選擇職業"));
        sender.sendMessage(Text.prefixed("&e/myth skill list|<技能> &7- 查看／施放技能"));
        sender.sendMessage(Text.prefixed("&e/myth rpg &7- 查看 RPG 檔案"));
        sender.sendMessage(Text.prefixed("&e/myth rpg allocate <str|agi|int|vit> [點數] &7- 分配屬性點"));
        sender.sendMessage(Text.prefixed("&e/myth build list|preview|place <模板> &7- 自動建築"));
        sender.sendMessage(Text.prefixed("&e/myth quest list|accept <任務> &7- 任務"));
        sender.sendMessage(Text.prefixed("&e/myth boss list &7- Boss 列表"));
        sender.sendMessage(Text.prefixed("&e/myth item list &7- 自訂裝備列表"));
        sender.sendMessage(Text.prefixed("&e/myth war status|register <公會>|join <公會> &7- 公會戰（固定 4 個公會）"));
        sender.sendMessage(Text.prefixed("&e/myth link &7- 取得網站會員綁定碼（/myth link status 查綁定）"));
        if (sender.hasPermission("mythrpggw.admin")) {
            sender.sendMessage(Text.prefixed("&c/myth crate givekey <玩家> <寶箱> [數量] [physical]"));
            sender.sendMessage(Text.prefixed("&c/myth crate setblock <寶箱> &7- 把看著的方塊設為寶箱"));
            sender.sendMessage(Text.prefixed("&c/myth rpg givexp <玩家> <經驗>"));
            sender.sendMessage(Text.prefixed("&c/myth reload"));
        }
        return true;
    }

    private boolean crate(CommandSender sender, String[] args) {
        if (args.length < 2) return help(sender);
        return switch (args[1].toLowerCase()) {
            case "list" -> {
                plugin.crates().all().values().forEach(crate -> sender.sendMessage(
                        Text.prefixed("&e" + crate.id() + " &r" + crate.displayName()
                                + " &7(" + crate.rewards().size() + " 種獎勵)")));
                yield true;
            }
            case "preview" -> preview(sender, args);
            case "open" -> open(sender, args);
            case "keys" -> keys(sender);
            case "givekey" -> giveKey(sender, args);
            case "setblock" -> setBlock(sender, args);
            default -> help(sender);
        };
    }

    private CrateDefinition requireCrate(CommandSender sender, String[] args, int index) {
        if (args.length <= index) {
            sender.sendMessage(Text.prefixed("&c請指定寶箱名稱。"));
            return null;
        }
        CrateDefinition crate = plugin.crates().get(args[index]);
        if (crate == null) sender.sendMessage(Text.prefixed("&c找不到寶箱：" + args[index]));
        return crate;
    }

    private boolean preview(CommandSender sender, String[] args) {
        CrateDefinition crate = requireCrate(sender, args, 2);
        if (crate == null) return true;
        double total = crate.totalWeight();
        sender.sendMessage(Text.prefixed(crate.displayName() + " &7獎勵一覽："));
        for (Reward reward : crate.rewards()) {
            double percent = total <= 0 ? 0 : reward.weight() / total * 100.0;
            sender.sendMessage(Text.prefixed("&f" + reward.displayName()
                    + " &7x" + reward.amount()
                    + " &8(" + String.format("%.1f", percent) + "%)"
                    + (reward.rpgXp() > 0 ? " &b+" + reward.rpgXp() + " 經驗" : "")));
        }
        return true;
    }

    private boolean open(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.prefixed("&c只有玩家能開箱。"));
            return true;
        }
        CrateDefinition crate = requireCrate(sender, args, 2);
        if (crate != null) plugin.openCrate(player, crate);
        return true;
    }

    private boolean keys(CommandSender sender) {
        if (!(sender instanceof Player player)) return true;
        Map<String, Integer> all = plugin.keys().all(player.getUniqueId());
        if (all.isEmpty()) {
            player.sendMessage(Text.prefixed("&7你目前沒有虛擬鑰匙。"));
        } else {
            all.forEach((crateId, amount) -> {
                CrateDefinition crate = plugin.crates().get(crateId);
                String name = crate == null ? crateId : crate.keyName();
                player.sendMessage(Text.prefixed(name + " &fx" + amount));
            });
        }
        return true;
    }

    private boolean giveKey(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
        if (args.length < 4) return help(sender);
        Player target = Bukkit.getPlayerExact(args[2]);
        CrateDefinition crate = requireCrate(sender, args, 3);
        if (target == null || crate == null) {
            if (target == null) sender.sendMessage(Text.prefixed("&c找不到玩家：" + args[2]));
            return true;
        }
        int amount = args.length > 4 ? parseInt(args[4], 1) : 1;
        boolean physical = args.length > 5 && args[5].equalsIgnoreCase("physical");
        if (physical) {
            target.getInventory().addItem(plugin.physicalKey(crate, amount));
        } else {
            plugin.keys().add(target.getUniqueId(), crate.id(), amount);
        }
        sender.sendMessage(Text.prefixed("&a已給 " + target.getName() + " "
                + crate.keyName() + " &ax" + amount + (physical ? "（實體）" : "（虛擬）")));
        target.sendMessage(Text.prefixed("&a你獲得了 " + crate.keyName() + " &ax" + amount));
        return true;
    }

    private boolean setBlock(CommandSender sender, String[] args) {
        if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
        if (!(sender instanceof Player player)) return true;
        CrateDefinition crate = requireCrate(sender, args, 2);
        if (crate == null) return true;
        Block block = player.getTargetBlockExact(6);
        if (block == null) {
            player.sendMessage(Text.prefixed("&c請看著要設定為寶箱的方塊。"));
            return true;
        }
        plugin.setCrateBlock(block, crate);
        player.sendMessage(Text.prefixed("&a已將該方塊設為 " + crate.displayName() + "&a。"));
        return true;
    }

    private boolean clazz(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            plugin.classes().all().values().forEach(definition -> {
                sender.sendMessage(Text.prefixed("&e" + definition.id() + " &r"
                        + definition.displayName() + " &7- " + definition.description()));
                definition.skills().forEach(skill -> sender.sendMessage(Text.prefixed(
                        "  &f" + skill.displayName() + " &7(等級 " + skill.unlockLevel()
                                + " 解鎖) " + skill.description())));
            });
            return true;
        }
        if (args[1].equalsIgnoreCase("choose")) {
            if (!(sender instanceof Player player)) return true;
            if (args.length < 3) return help(sender);
            ClassDefinition definition = plugin.classes().get(args[2]);
            if (definition == null) {
                sender.sendMessage(Text.prefixed("&c找不到職業：" + args[2]));
                return true;
            }
            plugin.chooseClass(player, definition);
            return true;
        }
        return help(sender);
    }

    private boolean skill(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.prefixed("&c只有玩家能使用技能。"));
            return true;
        }
        PlayerProfile profile = plugin.profiles().get(player.getUniqueId());
        ClassDefinition definition = plugin.classes().of(profile);
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            sender.sendMessage(Text.prefixed(definition.displayName()
                    + " &7技能（魔力 " + (int) plugin.skills().mana(player)
                    + "/" + (int) plugin.skills().maxMana(player) + "）："));
            for (SkillDefinition skill : definition.skills()) {
                boolean unlocked = profile.level() >= skill.unlockLevel();
                long cooldown = plugin.skills().cooldownRemainingSeconds(player, skill);
                sender.sendMessage(Text.prefixed((unlocked ? "&a" : "&8") + skill.id()
                        + " &r" + skill.displayName() + " &7" + skill.description()
                        + (unlocked ? (cooldown > 0 ? " &e(冷卻 " + cooldown + " 秒)" : " &a(可用)")
                        : " &8(等級 " + skill.unlockLevel() + " 解鎖)")));
            }
            sender.sendMessage(Text.prefixed("&7施放：/myth skill <技能id>，或右鍵技能道具。"));
            return true;
        }
        if (args[1].equalsIgnoreCase("item")) {
            if (args.length < 3) return help(sender);
            SkillDefinition skill = definition.skill(args[2]);
            if (skill == null || profile.level() < skill.unlockLevel()) {
                sender.sendMessage(Text.prefixed("&c你還沒有解鎖這個技能。"));
                return true;
            }
            player.getInventory().addItem(plugin.skillItem(definition, skill));
            sender.sendMessage(Text.prefixed("&a已給你技能道具：" + skill.displayName()));
            return true;
        }
        plugin.skills().cast(player, args[1]);
        return true;
    }

    private boolean build(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            plugin.builds().all().values().forEach(template -> sender.sendMessage(
                    Text.prefixed("&e" + template.id() + " &r" + template.displayName()
                            + " &7" + template.sizeX() + "x" + template.sizeZ()
                            + "x" + template.sizeY() + " - " + template.description())));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.prefixed("&c只有玩家能使用自動建築。"));
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "preview", "place" -> {
                if (args.length < 3) return help(sender);
                BuildTemplate template = plugin.builds().get(args[2]);
                if (template == null) {
                    sender.sendMessage(Text.prefixed("&c找不到模板：" + args[2]));
                    return true;
                }
                int requested = args.length > 3 ? parseInt(args[3], -1) : -1;
                int rotation = plugin.builds().rotationFor(player, requested);
                if (args[1].equalsIgnoreCase("preview")) {
                    plugin.builds().preview(player, template, rotation);
                } else {
                    plugin.builds().place(player, template, rotation);
                }
                return true;
            }
            case "cancel" -> {
                plugin.builds().cancel(player);
                return true;
            }
            case "pos1", "pos2" -> {
                if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                plugin.builds().setSelection(player, args[1].equalsIgnoreCase("pos1") ? 0 : 1);
                sender.sendMessage(Text.prefixed("&a已設定選區 " + args[1] + "。"));
                return true;
            }
            case "save" -> {
                if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                if (args.length < 3) return help(sender);
                String error = plugin.builds().capture(player, args[2]);
                sender.sendMessage(Text.prefixed(error == null
                        ? "&a模板 " + args[2] + " 已儲存，之後可用 /myth build place " + args[2]
                        : "&c" + error));
                return true;
            }
            default -> {
                return help(sender);
            }
        }
    }

    private boolean quest(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            plugin.quests().all().values().forEach(quest -> sender.sendMessage(
                    Text.prefixed("&e" + quest.id() + " &r" + quest.displayName()
                            + " &7(等級 " + quest.requiredLevel() + ") " + quest.description())));
            if (sender instanceof Player player) {
                var active = plugin.quests().activeSummary(player);
                if (!active.isEmpty()) {
                    sender.sendMessage(Text.prefixed("&6進行中："));
                    active.forEach(line -> sender.sendMessage(Text.prefixed("  " + line)));
                }
            }
            return true;
        }
        if (!(sender instanceof Player player)) return true;
        if (args.length < 3) return help(sender);
        QuestDefinition quest = plugin.quests().get(args[2]);
        if (quest == null) {
            sender.sendMessage(Text.prefixed("&c找不到任務：" + args[2]));
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "accept" -> plugin.quests().accept(player, quest);
            case "abandon" -> plugin.quests().abandon(player, quest);
            default -> {
                return help(sender);
            }
        }
        return true;
    }

    private boolean boss(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            plugin.bosses().all().values().forEach(boss -> sender.sendMessage(
                    Text.prefixed("&e" + boss.id() + " &r" + boss.displayName()
                            + " &7生命 " + (int) boss.health()
                            + "、攻擊 " + (int) boss.damage()
                            + "，獎勵 " + boss.rewardXp() + " 經驗＋寶箱鑰匙")));
            return true;
        }
        if (args[1].equalsIgnoreCase("spawn")) {
            if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
            if (!(sender instanceof Player player)) return true;
            if (args.length < 3) return help(sender);
            BossDefinition boss = plugin.bosses().get(args[2]);
            if (boss == null) {
                sender.sendMessage(Text.prefixed("&c找不到 Boss：" + args[2]));
                return true;
            }
            plugin.bosses().spawn(boss, player.getLocation());
            return true;
        }
        return help(sender);
    }

    private boolean item(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            plugin.items().all().values().forEach(item -> sender.sendMessage(
                    Text.prefixed("&e" + item.id() + " " + item.rarity().colorCode()
                            + item.displayName() + " &7[" + item.rarity().displayName()
                            + "] 需求等級 " + item.requiredLevel())));
            return true;
        }
        if (!(sender instanceof Player player)) return true;
        switch (args[1].toLowerCase()) {
            case "give" -> {
                if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                if (args.length < 4) return help(sender);
                Player target = Bukkit.getPlayerExact(args[2]);
                ItemDefinition definition = plugin.items().get(args[3]);
                if (target == null || definition == null) {
                    sender.sendMessage(Text.prefixed("&c找不到玩家或裝備。"));
                    return true;
                }
                target.getInventory().addItem(plugin.items().create(definition));
                sender.sendMessage(Text.prefixed("&a已給 " + target.getName() + " "
                        + definition.rarity().colorCode() + definition.displayName()));
                return true;
            }
            case "info" -> {
                ItemStack held = player.getInventory().getItemInMainHand();
                ItemDefinition definition = plugin.items().definitionOf(held);
                if (definition == null) {
                    sender.sendMessage(Text.prefixed("&7手上拿的不是自訂裝備。"));
                    return true;
                }
                sender.sendMessage(Text.prefixed(definition.rarity().colorCode()
                        + definition.displayName() + " &7[" + definition.rarity().displayName()
                        + "] 需求等級 " + definition.requiredLevel()));
                plugin.items().attributesOf(held).forEach((type, value) ->
                        sender.sendMessage(Text.prefixed("  &a" + type.displayName()
                                + " " + (value >= 0 ? "+" : "") + value)));
                return true;
            }
            case "setattr" -> {
                if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                if (args.length < 4) return help(sender);
                AttributeType type = AttributeType.parse(args[2]);
                if (type == null) {
                    sender.sendMessage(Text.prefixed("&c屬性請用 str／agi／int／vit。"));
                    return true;
                }
                double value;
                try {
                    value = Double.parseDouble(args[3]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(Text.prefixed("&c數值格式錯誤：" + args[3]));
                    return true;
                }
                ItemStack held = player.getInventory().getItemInMainHand();
                if (!plugin.items().setAttribute(held, type, value)) {
                    sender.sendMessage(Text.prefixed("&7手上拿的不是自訂裝備。"));
                    return true;
                }
                plugin.applyStats(player);
                sender.sendMessage(Text.prefixed("&a已修改手上裝備的"
                        + type.displayName() + "為 " + value + "。"));
                return true;
            }
            default -> {
                return help(sender);
            }
        }
    }

    private boolean rpg(CommandSender sender, String[] args) {
        if (args.length > 1 && args[1].equalsIgnoreCase("givexp")) {
            if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
            if (args.length < 4) return help(sender);
            Player target = Bukkit.getPlayerExact(args[2]);
            if (target == null) {
                sender.sendMessage(Text.prefixed("&c找不到玩家：" + args[2]));
                return true;
            }
            plugin.addXp(target, parseInt(args[3], 0));
            return true;
        }
        if (!(sender instanceof Player player)) return true;
        PlayerProfile profile = plugin.profiles().get(player.getUniqueId());
        if (args.length > 1 && args[1].equalsIgnoreCase("allocate")) {
            if (args.length < 3) return help(sender);
            AttributeType type = AttributeType.parse(args[2]);
            if (type == null) {
                sender.sendMessage(Text.prefixed("&c屬性請用 str／agi／int／vit。"));
                return true;
            }
            int amount = args.length > 3 ? parseInt(args[3], 1) : 1;
            if (!profile.allocate(type, amount)) {
                sender.sendMessage(Text.prefixed("&c屬性點不足（可用 "
                        + profile.attributePoints() + " 點）。"));
                return true;
            }
            plugin.profiles().save(profile);
            plugin.applyStats(player);
            sender.sendMessage(Text.prefixed("&a" + type.displayName() + " +" + amount
                    + "（剩餘屬性點 " + profile.attributePoints() + "）"));
            return true;
        }
        if (args.length > 1 && args[1].equalsIgnoreCase("resetstats")) {
            profile.refundAllocation();
            plugin.profiles().save(profile);
            plugin.applyStats(player);
            sender.sendMessage(Text.prefixed("&a屬性點已重置（可用 "
                    + profile.attributePoints() + " 點）。"));
            return true;
        }
        ClassDefinition definition = plugin.classes().of(profile);
        long next = plugin.xpCurve().xpForNextLevel(profile.level());
        player.sendMessage(Text.prefixed("&e職業：&r" + definition.displayName()
                + " &7(" + definition.id() + ")"));
        player.sendMessage(Text.prefixed("&e等級：&f" + profile.level()
                + (next == Long.MAX_VALUE ? " &7(已滿級)"
                : " &7(經驗 " + profile.xp() + " / " + next + ")")
                + " &9魔力 " + (int) plugin.skills().mana(player)
                + "/" + (int) plugin.skills().maxMana(player)));
        StringBuilder stats = new StringBuilder();
        for (AttributeType type : AttributeType.values()) {
            double total = plugin.totalAttribute(player, type);
            double bonus = total - definition.attribute(profile, type);
            stats.append("&e").append(type.displayName()).append(" &f")
                    .append(String.format("%.1f", total));
            if (Math.abs(bonus) > 0.01) {
                stats.append(" &a(裝備+").append(String.format("%.0f", bonus)).append(")");
            }
            stats.append("  ");
        }
        player.sendMessage(Text.prefixed(stats.toString().trim()));
        player.sendMessage(Text.prefixed("&e可用屬性點：&f" + profile.attributePoints()
                + " &7(/myth rpg allocate <屬性> [點數])"));
        return true;
    }

    private boolean reload(CommandSender sender) {
        if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
        plugin.reloadAll();
        sender.sendMessage(Text.prefixed("&a已重新載入設定與寶箱定義。"));
        return true;
    }

    private boolean war(CommandSender sender, String[] args) {
        String action = args.length < 2 ? "status" : args[1].toLowerCase();
        switch (action) {
            case "status", "list", "score" -> {
                plugin.war().statusLines().forEach(line ->
                        sender.sendMessage(Text.prefixed(line)));
                return true;
            }
            case "start", "stop", "cancel" -> {
                if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                if (action.equals("start")) {
                    String error = plugin.war().start();
                    if (error != null) sender.sendMessage(Text.prefixed("&c" + error));
                } else if (!plugin.war().isRunning()) {
                    sender.sendMessage(Text.prefixed("&7公會戰沒有在進行中。"));
                } else {
                    plugin.war().stop(action.equals("stop"));
                }
                return true;
            }
            default -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Text.prefixed("&7這個指令要在遊戲內使用。"));
                    return true;
                }
                switch (action) {
                    case "register" -> {
                        if (args.length < 3) return help(sender);
                        String error = plugin.war().register(player, args[2]);
                        sender.sendMessage(Text.prefixed(error != null ? "&c" + error
                                : "&a公會「" + args[2] + "」報名成功，你是會長。"));
                        return true;
                    }
                    case "join" -> {
                        if (args.length < 3) return help(sender);
                        String error = plugin.war().join(player, args[2]);
                        sender.sendMessage(Text.prefixed(error != null ? "&c" + error
                                : "&a已加入公會「" + args[2] + "」。"));
                        return true;
                    }
                    case "leave" -> {
                        String error = plugin.war().leave(player);
                        sender.sendMessage(Text.prefixed(error != null ? "&c" + error
                                : "&a已離開公會。"));
                        return true;
                    }
                    case "invite" -> {
                        if (args.length < 3) return help(sender);
                        Player target = Bukkit.getPlayerExact(args[2]);
                        if (target == null) {
                            sender.sendMessage(Text.prefixed("&c找不到線上玩家 " + args[2] + "。"));
                            return true;
                        }
                        String error = plugin.war().invite(player, target);
                        sender.sendMessage(Text.prefixed(error != null ? "&c" + error
                                : "&a已邀請 " + target.getName() + " 加入公會。"));
                        return true;
                    }
                    case "accept" -> {
                        String error = plugin.war().acceptInvite(player,
                                args.length >= 3 ? args[2] : null);
                        sender.sendMessage(Text.prefixed(error != null ? "&c" + error
                                : "&a已加入公會！"));
                        return true;
                    }
                    case "decline" -> {
                        String error = plugin.war().declineInvite(player,
                                args.length >= 3 ? args[2] : null);
                        sender.sendMessage(Text.prefixed(error != null ? "&c" + error
                                : "&7已拒絕邀請。"));
                        return true;
                    }
                    case "invites" -> {
                        var pending = plugin.war().pendingInvites(player);
                        sender.sendMessage(Text.prefixed(pending.isEmpty()
                                ? "&7你沒有待處理的公會邀請。"
                                : "&e待處理邀請：" + String.join("、", pending)
                                + "（/myth war accept <公會名>）"));
                        return true;
                    }
                    case "kick", "promote", "demote" -> {
                        if (args.length < 3) return help(sender);
                        Player target = Bukkit.getPlayerExact(args[2]);
                        if (target == null) {
                            sender.sendMessage(Text.prefixed("&c找不到線上玩家 " + args[2] + "。"));
                            return true;
                        }
                        String error = switch (action) {
                            case "kick" -> plugin.war().kick(player, target);
                            case "promote" -> plugin.war().setOfficer(player, target, true);
                            default -> plugin.war().setOfficer(player, target, false);
                        };
                        sender.sendMessage(Text.prefixed(error != null ? "&c" + error
                                : "&a完成。"));
                        return true;
                    }
                    case "members" -> {
                        plugin.war().memberLines(player).forEach(line ->
                                sender.sendMessage(Text.prefixed(line)));
                        return true;
                    }
                    case "setpoint" -> {
                        if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                        if (args.length < 3) return help(sender);
                        plugin.war().setPoint(args[2], player.getLocation());
                        sender.sendMessage(Text.prefixed("&a佔領點「" + args[2] + "」已設定在你的位置。"));
                        return true;
                    }
                    case "delpoint" -> {
                        if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                        if (args.length < 3) return help(sender);
                        sender.sendMessage(Text.prefixed(plugin.war().removePoint(args[2])
                                ? "&a已刪除佔領點「" + args[2] + "」。" : "&c找不到該佔領點。"));
                        return true;
                    }
                    case "setcamp" -> {
                        if (!sender.hasPermission("mythrpggw.admin")) return deny(sender);
                        if (args.length < 3) return help(sender);
                        int index;
                        try {
                            index = Integer.parseInt(args[2]);
                        } catch (NumberFormatException e) {
                            sender.sendMessage(Text.prefixed("&c營地編號請填 1~4。"));
                            return true;
                        }
                        if (index < 1 || index > 4) {
                            sender.sendMessage(Text.prefixed("&c營地編號請填 1~4。"));
                            return true;
                        }
                        plugin.war().setCamp(index, player.getLocation());
                        sender.sendMessage(Text.prefixed("&a" + index + " 號公會營地已設定在你的位置。"));
                        return true;
                    }
                    default -> {
                        return help(sender);
                    }
                }
            }
        }
    }

    private boolean deny(CommandSender sender) {
        sender.sendMessage(Text.prefixed("&c你沒有權限。"));
        return true;
    }

    private int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("crate", "class", "skill", "build", "quest", "boss", "item", "war", "rpg", "reload"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("class")) {
            options.addAll(List.of("list", "choose"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("class")
                && args[1].equalsIgnoreCase("choose")) {
            options.addAll(plugin.classes().all().keySet());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("rpg")) {
            options.addAll(List.of("allocate", "resetstats", "givexp"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("rpg")
                && args[1].equalsIgnoreCase("allocate")) {
            options.addAll(List.of("str", "agi", "int", "vit"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("build")) {
            options.addAll(List.of("list", "preview", "place", "cancel", "pos1", "pos2", "save"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("build")
                && List.of("preview", "place").contains(args[1].toLowerCase())) {
            options.addAll(plugin.builds().all().keySet());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("quest")) {
            options.addAll(List.of("list", "accept", "abandon"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("quest")) {
            options.addAll(plugin.quests().all().keySet());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("boss")) {
            options.addAll(List.of("list", "spawn"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("boss")
                && args[1].equalsIgnoreCase("spawn")) {
            options.addAll(plugin.bosses().all().keySet());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("war")) {
            options.addAll(List.of("status", "register", "join", "leave", "invite",
                    "accept", "decline", "invites", "kick", "promote", "demote",
                    "members", "setpoint", "delpoint", "setcamp", "start", "stop", "cancel"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("crate")) {
            options.addAll(List.of("list", "preview", "open", "keys", "givekey", "setblock"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("crate")
                && List.of("preview", "open", "setblock").contains(args[1].toLowerCase())) {
            options.addAll(plugin.crates().all().keySet());
        } else if (args.length == 4 && args[1].equalsIgnoreCase("givekey")) {
            options.addAll(plugin.crates().all().keySet());
        }
        String prefix = args[args.length - 1].toLowerCase();
        return options.stream().filter(o -> o.toLowerCase().startsWith(prefix)).toList();
    }

    private boolean link(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.prefixed("&c只有玩家可以使用會員綁定。"));
            return true;
        }
        if (args.length > 1 && args[1].equalsIgnoreCase("status")) {
            plugin.link().status(player);
        } else {
            plugin.link().requestCode(player);
        }
        return true;
    }
}
