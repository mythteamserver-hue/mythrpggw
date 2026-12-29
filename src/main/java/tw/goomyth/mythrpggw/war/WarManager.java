package tw.goomyth.mythrpggw.war;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;
import tw.goomyth.mythrpggw.YamlStore;
import tw.goomyth.mythrpggw.web.Json;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Guild war: fixed four guilds (config war.max-guilds), no colour teams.
 * Each guild registers, members join, guilds fight over capture points;
 * owning a point scores every second, kills score too. Winner members get
 * guild-war crate keys, everyone who fought gets RPG xp.
 */
public final class WarManager implements Listener {
    private final MythRpgGwPlugin plugin;
    private final YamlStore store;
    private final Map<String, Guild> guilds = new LinkedHashMap<>();
    private final Map<UUID, String> memberOf = new HashMap<>();
    private final Map<Integer, Location> camps = new HashMap<>();
    private final Map<String, Location> points = new LinkedHashMap<>();

    private boolean running;
    private long endsAtMillis;
    private ScheduledTask tickTask;
    private final Map<String, Integer> scores = new HashMap<>();
    private final Map<String, String> pointOwner = new HashMap<>();
    private final Map<String, Capture> captures = new HashMap<>();
    private final Map<UUID, Map<String, Long>> invites = new HashMap<>();
    private BossBar warBar;
    private final Map<UUID, Scoreboard> previousBoards = new HashMap<>();
    private final Map<UUID, Scoreboard> warBoards = new HashMap<>();

    private record Capture(String guild, int progressSeconds) {
    }

    private static final class Guild {
        final String name;
        final UUID leader;
        final int camp;
        final Set<UUID> members = new HashSet<>();
        final Set<UUID> officers = new HashSet<>();

        Guild(String name, UUID leader, int camp) {
            this.name = name;
            this.leader = leader;
            this.camp = camp;
            members.add(leader);
        }
    }

    public WarManager(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
        this.store = new YamlStore(plugin, "war-data.yml");
        load();
    }

    // ---------- config ----------
    private int maxGuilds() { return Math.max(2, plugin.getConfig().getInt("war.max-guilds", 4)); }
    private int minGuilds() { return Math.max(2, plugin.getConfig().getInt("war.min-guilds", 2)); }
    private int durationMinutes() { return Math.max(1, plugin.getConfig().getInt("war.duration-minutes", 15)); }
    private double captureRadius() { return plugin.getConfig().getDouble("war.capture-radius", 5); }
    private int captureSeconds() { return Math.max(1, plugin.getConfig().getInt("war.capture-seconds", 10)); }
    private int scorePerSecond() { return plugin.getConfig().getInt("war.score-per-second", 1); }
    private int killScore() { return plugin.getConfig().getInt("war.kill-score", 5); }

    public boolean isRunning() { return running; }
    public int guildCount() { return guilds.size(); }
    public int pointCount() { return points.size(); }
    public String guildOf(UUID player) { return memberOf.get(player); }

    // ---------- persistence ----------
    private void load() {
        ConfigurationSection root = store.data();
        ConfigurationSection guildSection = root.getConfigurationSection("guilds");
        if (guildSection != null) {
            for (String name : guildSection.getKeys(false)) {
                ConfigurationSection section = guildSection.getConfigurationSection(name);
                if (section == null) continue;
                Guild guild = new Guild(name,
                        UUID.fromString(section.getString("leader")),
                        section.getInt("camp", guilds.size() + 1));
                section.getStringList("members").forEach(raw ->
                        guild.members.add(UUID.fromString(raw)));
                section.getStringList("officers").forEach(raw ->
                        guild.officers.add(UUID.fromString(raw)));
                guilds.put(name, guild);
                guild.members.forEach(member -> memberOf.put(member, name));
            }
        }
        ConfigurationSection campSection = root.getConfigurationSection("camps");
        if (campSection != null) {
            for (String key : campSection.getKeys(false)) {
                Location location = campSection.getLocation(key);
                if (location != null) camps.put(Integer.parseInt(key), location);
            }
        }
        ConfigurationSection pointSection = root.getConfigurationSection("points");
        if (pointSection != null) {
            for (String name : pointSection.getKeys(false)) {
                Location location = pointSection.getLocation(name);
                if (location != null) points.put(name, location);
            }
        }
    }

    private void save() {
        ConfigurationSection root = store.data();
        root.set("guilds", null);
        guilds.values().forEach(guild -> {
            String path = "guilds." + guild.name;
            root.set(path + ".leader", guild.leader.toString());
            root.set(path + ".camp", guild.camp);
            root.set(path + ".members",
                    guild.members.stream().map(UUID::toString).toList());
            root.set(path + ".officers",
                    guild.officers.stream().map(UUID::toString).toList());
        });
        root.set("camps", null);
        camps.forEach((index, location) -> root.set("camps." + index, location));
        root.set("points", null);
        points.forEach((name, location) -> root.set("points." + name, location));
        store.save();
    }

    // ---------- guild registration ----------
    public String register(Player leader, String name) {
        if (running) return "公會戰進行中，不能報名。";
        if (memberOf.containsKey(leader.getUniqueId())) return "你已經屬於公會「"
                + memberOf.get(leader.getUniqueId()) + "」，先 /myth war leave 離開。";
        if (guilds.containsKey(name)) return "公會「" + name + "」已經報名了，成員請用 /myth war join " + name;
        if (guilds.size() >= maxGuilds()) return "本場公會戰固定 " + maxGuilds()
                + " 個公會，名額已滿。";
        Guild guild = new Guild(name, leader.getUniqueId(), guilds.size() + 1);
        guilds.put(name, guild);
        memberOf.put(leader.getUniqueId(), name);
        save();
        Bukkit.broadcast(Text.prefixed("&e公會「" + name + "」報名公會戰（"
                + guilds.size() + "/" + maxGuilds() + "），營地 " + guild.camp + " 號。"));
        return null;
    }

    public String join(Player player, String name) {
        if (plugin.getConfig().getBoolean("war.invite-only", true)) {
            return "本服公會採邀請制，請等會長或幹部用 /myth war invite 邀請你，"
                    + "再用 /myth war accept 接受。";
        }
        Guild guild = guilds.get(name);
        if (guild == null) return "找不到已報名的公會「" + name + "」。";
        String current = memberOf.get(player.getUniqueId());
        if (name.equals(current)) return "你已經在「" + name + "」了。";
        if (current != null) return "你已經屬於「" + current + "」，先 /myth war leave。";
        guild.members.add(player.getUniqueId());
        memberOf.put(player.getUniqueId(), name);
        save();
        if (running) showDisplay(player);
        return null;
    }

    public String leave(Player player) {
        String name = memberOf.remove(player.getUniqueId());
        if (name == null) return "你不在任何參戰公會。";
        Guild guild = guilds.get(name);
        if (guild != null) {
            guild.members.remove(player.getUniqueId());
            if (guild.members.isEmpty() && !running) guilds.remove(name);
        }
        save();
        hideDisplay(player);
        return null;
    }

    // ---------- member invitations ----------
    private boolean canManage(Player player, Guild guild) {
        return guild.leader.equals(player.getUniqueId())
                || guild.officers.contains(player.getUniqueId());
    }

    private void pruneInvites(UUID player) {
        Map<String, Long> pending = invites.get(player);
        if (pending == null) return;
        long now = System.currentTimeMillis();
        pending.values().removeIf(expiry -> expiry < now);
        if (pending.isEmpty()) invites.remove(player);
    }

    public String invite(Player inviter, Player target) {
        String guildName = memberOf.get(inviter.getUniqueId());
        if (guildName == null) return "你不在任何參戰公會，先報名或加入公會。";
        Guild guild = guilds.get(guildName);
        if (!canManage(inviter, guild)) return "只有會長或幹部可以邀請成員。";
        if (memberOf.containsKey(target.getUniqueId())) {
            return target.getName() + " 已經屬於公會「"
                    + memberOf.get(target.getUniqueId()) + "」。";
        }
        int maxMembers = plugin.getConfig().getInt("war.max-members", 0);
        if (maxMembers > 0 && guild.members.size() >= maxMembers) {
            return "公會成員已達上限 " + maxMembers + " 人。";
        }
        long minutes = Math.max(1,
                plugin.getConfig().getLong("war.invite-expire-minutes", 5));
        invites.computeIfAbsent(target.getUniqueId(), key -> new HashMap<>())
                .put(guildName, System.currentTimeMillis() + minutes * 60_000L);
        target.sendMessage(Text.prefixed("&e公會「" + guildName + "」邀請你加入！"
                + "輸入 &a/myth war accept " + guildName + " &e接受、"
                + "&c/myth war decline " + guildName + " &e拒絕（" + minutes + " 分鐘內有效）。"));
        return null;
    }

    public List<String> pendingInvites(Player player) {
        pruneInvites(player.getUniqueId());
        Map<String, Long> pending = invites.get(player.getUniqueId());
        return pending == null ? List.of() : new ArrayList<>(pending.keySet());
    }

    public String acceptInvite(Player player, String guildName) {
        pruneInvites(player.getUniqueId());
        Map<String, Long> pending = invites.get(player.getUniqueId());
        if (pending == null || pending.isEmpty()) return "你沒有待處理的公會邀請。";
        String name = guildName;
        if (name == null) {
            if (pending.size() > 1) return "你有多個邀請：" + String.join("、", pending.keySet())
                    + "，請用 /myth war accept <公會名> 指定。";
            name = pending.keySet().iterator().next();
        }
        if (!pending.containsKey(name)) return "沒有來自公會「" + name + "」的邀請（可能已過期）。";
        Guild guild = guilds.get(name);
        if (guild == null) return "公會「" + name + "」已不存在。";
        if (memberOf.containsKey(player.getUniqueId())) {
            return "你已經屬於公會「" + memberOf.get(player.getUniqueId()) + "」。";
        }
        int maxMembers = plugin.getConfig().getInt("war.max-members", 0);
        if (maxMembers > 0 && guild.members.size() >= maxMembers) {
            return "公會「" + name + "」成員已達上限。";
        }
        pending.remove(name);
        guild.members.add(player.getUniqueId());
        memberOf.put(player.getUniqueId(), name);
        save();
        if (running) showDisplay(player);
        String joinedName = name;
        guild.members.forEach(member -> {
            Player online = Bukkit.getPlayer(member);
            if (online != null && !online.equals(player)) {
                online.sendMessage(Text.prefixed("&a" + player.getName()
                        + " 加入了公會「" + joinedName + "」。"));
            }
        });
        return null;
    }

    public String declineInvite(Player player, String guildName) {
        pruneInvites(player.getUniqueId());
        Map<String, Long> pending = invites.get(player.getUniqueId());
        if (pending == null || pending.isEmpty()) return "你沒有待處理的公會邀請。";
        if (guildName == null) {
            invites.remove(player.getUniqueId());
            return null;
        }
        if (pending.remove(guildName) == null) {
            return "沒有來自公會「" + guildName + "」的邀請。";
        }
        return null;
    }

    public String kick(Player actor, Player target) {
        String guildName = memberOf.get(actor.getUniqueId());
        if (guildName == null) return "你不在任何參戰公會。";
        Guild guild = guilds.get(guildName);
        if (!canManage(actor, guild)) return "只有會長或幹部可以踢除成員。";
        if (!guildName.equals(memberOf.get(target.getUniqueId()))) {
            return target.getName() + " 不是「" + guildName + "」的成員。";
        }
        if (guild.leader.equals(target.getUniqueId())) return "不能踢除會長。";
        if (guild.officers.contains(target.getUniqueId())
                && !guild.leader.equals(actor.getUniqueId())) {
            return "幹部不能踢除其他幹部，請會長處理。";
        }
        guild.members.remove(target.getUniqueId());
        guild.officers.remove(target.getUniqueId());
        memberOf.remove(target.getUniqueId());
        save();
        hideDisplay(target);
        target.sendMessage(Text.prefixed("&c你已被移出公會「" + guildName + "」。"));
        return null;
    }

    public String setOfficer(Player actor, Player target, boolean officer) {
        String guildName = memberOf.get(actor.getUniqueId());
        if (guildName == null) return "你不在任何參戰公會。";
        Guild guild = guilds.get(guildName);
        if (!guild.leader.equals(actor.getUniqueId())) return "只有會長可以任免幹部。";
        if (!guildName.equals(memberOf.get(target.getUniqueId()))) {
            return target.getName() + " 不是「" + guildName + "」的成員。";
        }
        if (guild.leader.equals(target.getUniqueId())) return "會長不需要幹部身分。";
        if (officer) guild.officers.add(target.getUniqueId());
        else guild.officers.remove(target.getUniqueId());
        save();
        target.sendMessage(Text.prefixed(officer
                ? "&a你被任命為公會「" + guildName + "」的幹部，可以邀請與踢除成員。"
                : "&7你的公會幹部身分已被解除。"));
        return null;
    }

    public List<String> memberLines(Player player) {
        String guildName = memberOf.get(player.getUniqueId());
        if (guildName == null) return List.of("&7你不在任何參戰公會。");
        Guild guild = guilds.get(guildName);
        List<String> lines = new ArrayList<>();
        lines.add("&e公會「" + guildName + "」成員（" + guild.members.size() + " 人）");
        guild.members.forEach(member -> {
            Player online = Bukkit.getPlayer(member);
            String role = guild.leader.equals(member) ? "&6會長"
                    : guild.officers.contains(member) ? "&b幹部" : "&7成員";
            lines.add("  " + role + " &f"
                    + (online != null ? online.getName() : member.toString().substring(0, 8))
                    + (online != null ? " &a線上" : " &8離線"));
        });
        return lines;
    }

    // ---------- arena setup ----------
    public void setCamp(int index, Location location) {
        camps.put(index, location.clone());
        save();
    }

    public void setPoint(String name, Location location) {
        points.put(name, location.clone());
        save();
    }

    public boolean removePoint(String name) {
        if (points.remove(name) == null) return false;
        save();
        return true;
    }

    // ---------- war lifecycle ----------
    public String start() {
        if (running) return "公會戰已經在進行中。";
        if (guilds.size() < minGuilds()) return "至少需要 " + minGuilds()
                + " 個公會報名（目前 " + guilds.size() + " 個）。";
        if (points.isEmpty()) return "還沒有佔領點，管理員先站在點上用 /myth war setpoint <名稱> 設定。";
        running = true;
        scores.clear();
        pointOwner.clear();
        captures.clear();
        guilds.keySet().forEach(name -> scores.put(name, 0));
        endsAtMillis = System.currentTimeMillis() + durationMinutes() * 60_000L;
        guilds.values().forEach(guild -> {
            Location camp = camps.get(guild.camp);
            if (camp == null) return;
            guild.members.forEach(member -> {
                Player player = Bukkit.getPlayer(member);
                if (player != null) player.teleportAsync(camp);
            });
        });
        if (plugin.getConfig().getBoolean("war.show-bossbar", true)) {
            warBar = Bukkit.createBossBar("公會戰", BarColor.RED, BarStyle.SOLID);
        }
        guilds.values().forEach(guild -> guild.members.forEach(member -> {
            Player player = Bukkit.getPlayer(member);
            if (player != null) showDisplay(player);
        }));
        updateDisplay();
        Bukkit.broadcast(Text.prefixed("&c公會戰開始！" + guilds.size() + " 個公會搶佔 "
                + points.size() + " 個佔領點，時間 " + durationMinutes() + " 分鐘。"));
        tickTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                plugin, task -> tick(), 20L, 20L);
        return null;
    }

    public void stop(boolean settle) {
        if (!running) return;
        running = false;
        if (tickTask != null) tickTask.cancel();
        clearDisplays();
        if (!settle) {
            Bukkit.broadcast(Text.prefixed("&7公會戰已被管理員取消，不結算獎勵。"));
            return;
        }
        List<Map.Entry<String, Integer>> ranking = ranking();
        if (ranking.isEmpty()) return;
        String winner = ranking.get(0).getKey();
        int winnerKeys = plugin.getConfig().getInt("war.winner-keys", 2);
        long winnerXp = plugin.getConfig().getLong("war.winner-xp", 1000);
        long participantXp = plugin.getConfig().getLong("war.participant-xp", 200);
        guilds.values().forEach(guild -> guild.members.forEach(member -> {
            Player player = Bukkit.getPlayer(member);
            if (player == null) return;
            if (guild.name.equals(winner)) {
                plugin.keys().add(member, "guildwar", winnerKeys);
                plugin.addXp(player, winnerXp);
                player.sendMessage(Text.prefixed("&6公會戰勝利！獲得公會戰寶箱鑰匙 x"
                        + winnerKeys + "、經驗 " + winnerXp + "。"));
            } else {
                plugin.addXp(player, participantXp);
                player.sendMessage(Text.prefixed("&7公會戰結束，獲得參戰經驗 "
                        + participantXp + "。"));
            }
        }));
        StringBuilder board = new StringBuilder();
        ranking.forEach(entry -> board.append("&e").append(entry.getKey())
                .append(" &f").append(entry.getValue()).append(" 分  "));
        Bukkit.broadcast(Text.prefixed("&6公會戰結束！冠軍公會「" + winner + "」"));
        Bukkit.broadcast(Text.prefixed(board.toString()));
    }

    public List<Map.Entry<String, Integer>> ranking() {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(scores.entrySet());
        list.sort(Map.Entry.comparingByValue(Comparator.reverseOrder()));
        return list;
    }

    public long secondsLeft() {
        return Math.max(0, (endsAtMillis - System.currentTimeMillis()) / 1000);
    }

    // ---------- capture logic (once per second) ----------
    private void tick() {
        if (!running) return;
        if (System.currentTimeMillis() >= endsAtMillis) {
            stop(true);
            return;
        }
        points.forEach((pointName, location) -> {
            Set<String> present = new HashSet<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                String guild = memberOf.get(player.getUniqueId());
                if (guild == null) continue;
                Location playerLocation = player.getLocation();
                if (!playerLocation.getWorld().equals(location.getWorld())) continue;
                if (playerLocation.distanceSquared(location)
                        <= captureRadius() * captureRadius()) {
                    present.add(guild);
                }
            }
            if (present.size() == 1) {
                String guild = present.iterator().next();
                if (!guild.equals(pointOwner.get(pointName))) {
                    Capture capture = captures.get(pointName);
                    int progress = capture != null && capture.guild().equals(guild)
                            ? capture.progressSeconds() + 1 : 1;
                    if (progress >= captureSeconds()) {
                        pointOwner.put(pointName, guild);
                        captures.remove(pointName);
                        Bukkit.broadcast(Text.prefixed("&e公會「" + guild
                                + "」佔領了 &f" + pointName + "&e！"));
                    } else {
                        captures.put(pointName, new Capture(guild, progress));
                    }
                }
            } else if (present.size() > 1) {
                captures.remove(pointName); // contested: progress stalls
            }
            String owner = pointOwner.get(pointName);
            if (owner != null) scores.merge(owner, scorePerSecond(), Integer::sum);
        });
        updateDisplay();
    }

    // ---------- scoreboard + boss bar display ----------
    private void showDisplay(Player player) {
        if (warBar != null) warBar.addPlayer(player);
        if (!plugin.getConfig().getBoolean("war.show-scoreboard", true)) return;
        previousBoards.putIfAbsent(player.getUniqueId(), player.getScoreboard());
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = board.registerNewObjective(
                "mythwar", Criteria.DUMMY, Text.of("&6&l公會戰"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        warBoards.put(player.getUniqueId(), board);
        player.setScoreboard(board);
    }

    private void hideDisplay(Player player) {
        if (warBar != null) warBar.removePlayer(player);
        Scoreboard previous = previousBoards.remove(player.getUniqueId());
        warBoards.remove(player.getUniqueId());
        if (previous != null && player.isOnline()) player.setScoreboard(previous);
    }

    private void clearDisplays() {
        if (warBar != null) {
            warBar.removeAll();
            warBar = null;
        }
        new ArrayList<>(warBoards.keySet()).forEach(uuid -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) hideDisplay(player);
            else {
                previousBoards.remove(uuid);
                warBoards.remove(uuid);
            }
        });
    }

    private void updateDisplay() {
        if (!running) return;
        long left = secondsLeft();
        String time = String.format("%d:%02d", left / 60, left % 60);
        List<Map.Entry<String, Integer>> ranking = ranking();
        if (warBar != null) {
            String leader = ranking.isEmpty() ? "尚無" : ranking.get(0).getKey()
                    + " " + ranking.get(0).getValue() + " 分";
            warBar.setTitle("公會戰 剩餘 " + time + "｜領先：" + leader);
            double total = durationMinutes() * 60.0;
            warBar.setProgress(Math.max(0, Math.min(1, left / total)));
        }
        List<String> lines = new ArrayList<>();
        lines.add("§7剩餘時間 §f" + time);
        lines.add(" ");
        ranking.forEach(entry -> lines.add("§e" + entry.getKey()
                + " §f" + entry.getValue() + " 分"));
        lines.add("  ");
        points.keySet().forEach(name -> lines.add("§7" + name + " §f"
                + pointOwner.getOrDefault(name, "未佔領")));
        warBoards.values().forEach(board -> {
            Objective objective = board.getObjective("mythwar");
            if (objective == null) return;
            board.getEntries().forEach(board::resetScores);
            for (int i = 0; i < lines.size(); i++) {
                objective.getScore(lines.get(i)).setScore(lines.size() - i);
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (running && memberOf.containsKey(event.getPlayer().getUniqueId())) {
            showDisplay(event.getPlayer());
            updateDisplay();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (warBar != null) warBar.removePlayer(event.getPlayer());
        previousBoards.remove(uuid);
        warBoards.remove(uuid);
    }

    // ---------- combat rules ----------
    @EventHandler
    public void onFriendlyFire(EntityDamageByEntityEvent event) {
        if (!running || !(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player player) attacker = player;
        else if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player player) attacker = player;
        if (attacker == null) return;
        String victimGuild = memberOf.get(victim.getUniqueId());
        if (victimGuild != null && victimGuild.equals(memberOf.get(attacker.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (!running) return;
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null) return;
        String killerGuild = memberOf.get(killer.getUniqueId());
        String victimGuild = memberOf.get(victim.getUniqueId());
        if (killerGuild != null && victimGuild != null && !killerGuild.equals(victimGuild)) {
            scores.merge(killerGuild, killScore(), Integer::sum);
            killer.sendMessage(Text.prefixed("&a擊殺敵對公會成員，公會 +" + killScore() + " 分。"));
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!running) return;
        String guildName = memberOf.get(event.getPlayer().getUniqueId());
        if (guildName == null) return;
        Guild guild = guilds.get(guildName);
        Location camp = guild == null ? null : camps.get(guild.camp);
        if (camp != null) event.setRespawnLocation(camp);
    }

    // ---------- status ----------
    /** JSON snapshot for the website status API. */
    public String warJson() {
        StringBuilder builder = new StringBuilder("{");
        builder.append("\"running\":").append(running)
                .append(",\"secondsLeft\":").append(running ? secondsLeft() : 0)
                .append(",\"maxGuilds\":").append(maxGuilds())
                .append(",\"guilds\":[");
        boolean first = true;
        for (Guild guild : guilds.values()) {
            if (!first) builder.append(',');
            first = false;
            long online = guild.members.stream()
                    .filter(member -> Bukkit.getPlayer(member) != null).count();
            builder.append("{\"name\":").append(Json.quote(guild.name))
                    .append(",\"camp\":").append(guild.camp)
                    .append(",\"members\":").append(guild.members.size())
                    .append(",\"onlineMembers\":").append(online)
                    .append(",\"score\":").append(scores.getOrDefault(guild.name, 0))
                    .append('}');
        }
        builder.append("],\"points\":[");
        first = true;
        for (String pointName : points.keySet()) {
            if (!first) builder.append(',');
            first = false;
            builder.append("{\"name\":").append(Json.quote(pointName))
                    .append(",\"owner\":")
                    .append(Json.quote(pointOwner.get(pointName)))
                    .append('}');
        }
        return builder.append("]}").toString();
    }

    public List<String> statusLines() {
        List<String> lines = new ArrayList<>();
        lines.add("&e公會戰：" + (running ? "&c進行中，剩餘 " + secondsLeft() + " 秒"
                : "&7未開始") + " &7（固定 " + maxGuilds() + " 個公會）");
        guilds.values().forEach(guild -> lines.add("  &f" + guild.name
                + " &7營地 " + guild.camp + " 號，成員 " + guild.members.size()
                + (running ? "，&e" + scores.getOrDefault(guild.name, 0) + " 分" : "")));
        points.forEach((name, location) -> lines.add("  &7佔領點 &f" + name
                + (pointOwner.containsKey(name)
                ? " &e由「" + pointOwner.get(name) + "」佔領" : " &7未佔領")));
        return lines;
    }
}
