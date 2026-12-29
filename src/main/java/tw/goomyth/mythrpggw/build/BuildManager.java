package tw.goomyth.mythrpggw.build;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.block.structure.StructureRotation;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;
import tw.goomyth.mythrpggw.Text;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Auto-build engine: template library (built-in + captured), material cost,
 * gradual construction with protection-plugin checks, cancel with rollback.
 */
public final class BuildManager {
    private final MythRpgGwPlugin plugin;
    private final Map<String, BuildTemplate> templates = new LinkedHashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Location[]> selections = new HashMap<>();

    public BuildManager(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        templates.clear();
        BuiltinTemplates.all().forEach(template -> templates.put(template.id(), template));
        File dir = new File(plugin.getDataFolder(), "templates");
        File[] files = dir.listFiles((d, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                BuildTemplate template = loadTemplate(file);
                if (template != null) templates.put(template.id(), template);
            }
        }
        plugin.getLogger().info("Loaded " + templates.size() + " build templates");
    }

    public Map<String, BuildTemplate> all() {
        return Map.copyOf(templates);
    }

    public BuildTemplate get(String id) {
        return id == null ? null : templates.get(id.toLowerCase());
    }

    public boolean isBuilding(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    // ---- selection & capture ----

    public void setSelection(Player player, int index) {
        Location[] selection = selections.computeIfAbsent(player.getUniqueId(), k -> new Location[2]);
        selection[index] = player.getLocation().getBlock().getLocation();
    }

    /** Captures the selected cuboid as a custom template file. */
    public String capture(Player player, String id) {
        Location[] selection = selections.get(player.getUniqueId());
        if (selection == null || selection[0] == null || selection[1] == null) {
            return "請先用 /myth build pos1 與 pos2 設定選區兩角。";
        }
        Location a = selection[0];
        Location b = selection[1];
        if (!a.getWorld().equals(b.getWorld())) return "選區兩角必須在同一個世界。";
        int minX = Math.min(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ());
        int sizeX = Math.abs(a.getBlockX() - b.getBlockX()) + 1;
        int sizeY = Math.abs(a.getBlockY() - b.getBlockY()) + 1;
        int sizeZ = Math.abs(a.getBlockZ() - b.getBlockZ()) + 1;
        long volume = (long) sizeX * sizeY * sizeZ;
        int maxVolume = plugin.getConfig().getInt("build.max-template-volume", 32768);
        if (volume > maxVolume) return "選區太大（" + volume + " 格，上限 " + maxVolume + "）。";
        List<BlockPlacement> blocks = new ArrayList<>();
        for (int x = 0; x < sizeX; x++)
            for (int y = 0; y < sizeY; y++)
                for (int z = 0; z < sizeZ; z++) {
                    Block block = a.getWorld().getBlockAt(minX + x, minY + y, minZ + z);
                    if (block.getType().isAir()) continue;
                    blocks.add(new BlockPlacement(x, y, z, block.getType(),
                            block.getBlockData().getAsString()));
                }
        BuildTemplate template = new BuildTemplate(id.toLowerCase(), "&f" + id,
                "自訂模板", sizeX, sizeY, sizeZ, blocks);
        try {
            saveTemplate(template);
        } catch (IOException e) {
            return "儲存失敗：" + e.getMessage();
        }
        templates.put(template.id(), template);
        return null;
    }

    private void saveTemplate(BuildTemplate template) throws IOException {
        File dir = new File(plugin.getDataFolder(), "templates");
        if (!dir.exists()) dir.mkdirs();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("display-name", template.displayName());
        yaml.set("description", template.description());
        yaml.set("size-x", template.sizeX());
        yaml.set("size-y", template.sizeY());
        yaml.set("size-z", template.sizeZ());
        List<Map<String, Object>> blocks = new ArrayList<>();
        for (BlockPlacement block : template.blocks()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("x", block.x());
            entry.put("y", block.y());
            entry.put("z", block.z());
            entry.put("material", block.material().name());
            entry.put("data", block.blockData());
            blocks.add(entry);
        }
        yaml.set("blocks", blocks);
        yaml.save(new File(dir, template.id() + ".yml"));
    }

    private BuildTemplate loadTemplate(File file) {
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            String id = file.getName().replace(".yml", "").toLowerCase();
            List<BlockPlacement> blocks = new ArrayList<>();
            for (Map<?, ?> raw : yaml.getMapList("blocks")) {
                Material material = Material.matchMaterial(String.valueOf(raw.get("material")));
                if (material == null) continue;
                blocks.add(new BlockPlacement(
                        ((Number) raw.get("x")).intValue(),
                        ((Number) raw.get("y")).intValue(),
                        ((Number) raw.get("z")).intValue(),
                        material,
                        raw.get("data") == null ? null : String.valueOf(raw.get("data"))));
            }
            return new BuildTemplate(id,
                    yaml.getString("display-name", id),
                    yaml.getString("description", ""),
                    yaml.getInt("size-x", 1), yaml.getInt("size-y", 1), yaml.getInt("size-z", 1),
                    blocks);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to load template " + file.getName() + ": " + e.getMessage());
            return null;
        }
    }

    // ---- preview & placement ----

    /** Origin is the block the player stands on; rotation follows facing when -1. */
    public int rotationFor(Player player, int requested) {
        if (requested >= 0) return Math.floorMod(requested / 90, 4);
        float yaw = player.getLocation().getYaw();
        int facing = Math.floorMod(Math.round(yaw / 90f), 4);
        // Template front faces -Z (north). Turn it toward the player's facing.
        return switch (facing) {
            case 0 -> 2; // facing south -> front turns south
            case 1 -> 3; // facing west
            case 2 -> 0; // facing north
            default -> 1; // facing east
        };
    }

    public void preview(Player player, BuildTemplate template, int quarterTurns) {
        Location origin = player.getLocation().getBlock().getLocation();
        int sizeX = template.rotatedSizeX(quarterTurns);
        int sizeZ = template.rotatedSizeZ(quarterTurns);
        for (int x = 0; x <= sizeX; x++) {
            particle(player, origin, x, 0);
            particle(player, origin, x, sizeZ);
        }
        for (int z = 0; z <= sizeZ; z++) {
            particle(player, origin, 0, z);
            particle(player, origin, sizeX, z);
        }
        player.sendMessage(Text.prefixed(template.displayName() + " &7佔地 "
                + sizeX + "x" + sizeZ + "、高 " + template.sizeY()
                + "，共 " + template.blocks().size() + " 個方塊。"));
        sendCost(player, template);
    }

    private void particle(Player player, Location origin, int dx, int dz) {
        player.spawnParticle(Particle.HAPPY_VILLAGER,
                origin.clone().add(dx, 0.2, dz), 1, 0, 0, 0, 0);
    }

    public void sendCost(Player player, BuildTemplate template) {
        if (!plugin.getConfig().getBoolean("build.require-materials", true)) return;
        player.sendMessage(Text.prefixed("&7所需材料："));
        template.cost().entrySet().stream()
                .sorted(Map.Entry.<Material, Integer>comparingByValue().reversed())
                .limit(12)
                .forEach(entry -> {
                    int have = countItems(player, entry.getKey());
                    String color = have >= entry.getValue() ? "&a" : "&c";
                    player.sendMessage(Text.prefixed("  " + color + entry.getKey().name()
                            + " &7" + have + "/" + entry.getValue()));
                });
    }

    private int countItems(Player player, Material material) {
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == material) total += item.getAmount();
        }
        return total;
    }

    private boolean consumeMaterials(Player player, Map<Material, Integer> cost) {
        for (Map.Entry<Material, Integer> entry : cost.entrySet()) {
            if (countItems(player, entry.getKey()) < entry.getValue()) return false;
        }
        cost.forEach((material, amount) ->
                player.getInventory().removeItem(new ItemStack(material, amount)));
        return true;
    }

    private void refundMaterials(Player player, Map<Material, Integer> cost) {
        cost.forEach((material, amount) -> {
            Map<Integer, ItemStack> overflow =
                    player.getInventory().addItem(new ItemStack(material, amount));
            overflow.values().forEach(item ->
                    player.getWorld().dropItemNaturally(player.getLocation(), item));
        });
    }

    /** Starts gradual construction at the player's position. */
    public void place(Player player, BuildTemplate template, int quarterTurns) {
        if (isBuilding(player)) {
            player.sendMessage(Text.prefixed("&e你已經在施工中，用 /myth build cancel 取消。"));
            return;
        }
        boolean requireMaterials = plugin.getConfig().getBoolean("build.require-materials", true)
                && player.getGameMode() != GameMode.CREATIVE;
        Map<Material, Integer> cost = template.cost();
        if (requireMaterials && !consumeMaterials(player, cost)) {
            player.sendMessage(Text.prefixed("&c材料不足，先用 /myth build preview "
                    + template.id() + " 查看需求。"));
            return;
        }
        Location origin = player.getLocation().getBlock().getLocation();
        List<BlockPlacement> rotated = template.blocks().stream()
                .map(block -> block.rotated(quarterTurns, template.sizeX(), template.sizeZ()))
                .toList();
        Session session = new Session(player, template, origin, rotated, quarterTurns,
                requireMaterials ? cost : Map.of());
        sessions.put(player.getUniqueId(), session);
        player.sendMessage(Text.prefixed("&a開始建造 " + template.displayName()
                + "&a（" + rotated.size() + " 個方塊），/myth build cancel 可取消回復。"));
        int perTick = Math.max(1, plugin.getConfig().getInt("build.blocks-per-tick", 8));
        Bukkit.getRegionScheduler().runAtFixedRate(plugin, origin, task -> {
            if (!session.tick(perTick)) {
                task.cancel();
                sessions.remove(player.getUniqueId());
            }
        }, 1L, 1L);
    }

    public void cancel(Player player) {
        Session session = sessions.remove(player.getUniqueId());
        if (session == null) {
            player.sendMessage(Text.prefixed("&7你目前沒有在施工。"));
            return;
        }
        session.rollback();
        player.sendMessage(Text.prefixed("&e已取消施工並回復原狀，材料已退還。"));
    }

    /** One construction job; snapshot allows full rollback. */
    private final class Session {
        private final Player player;
        private final BuildTemplate template;
        private final Location origin;
        private final List<BlockPlacement> queue;
        private final int quarterTurns;
        private final Map<Material, Integer> paidCost;
        private final List<Map.Entry<Location, BlockData>> snapshot = new ArrayList<>();
        private int index;
        private boolean aborted;

        Session(Player player, BuildTemplate template, Location origin,
                List<BlockPlacement> queue, int quarterTurns, Map<Material, Integer> paidCost) {
            this.player = player;
            this.template = template;
            this.origin = origin;
            this.queue = queue;
            this.quarterTurns = quarterTurns;
            this.paidCost = paidCost;
        }

        /** Places up to {@code count} blocks; returns false when done/aborted. */
        boolean tick(int count) {
            if (aborted) return false;
            for (int i = 0; i < count && index < queue.size(); i++, index++) {
                BlockPlacement placement = queue.get(index);
                Location location = origin.clone().add(placement.x(), placement.y(), placement.z());
                Block block = location.getBlock();
                if (block.getType() == Material.BEDROCK) continue;
                BlockData data = blockDataFor(placement);
                // Let protection plugins (Residence etc.) veto each placement.
                BlockPlaceEvent event = new BlockPlaceEvent(block, block.getState(),
                        block.getRelative(org.bukkit.block.BlockFace.DOWN),
                        new ItemStack(placement.material()), player, true, EquipmentSlot.HAND);
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled()) {
                    aborted = true;
                    player.sendMessage(Text.prefixed(
                            "&c施工範圍被保護插件拒絕（可能壓到他人領地），已回復原狀並退還材料。"));
                    rollback();
                    return false;
                }
                snapshot.add(Map.entry(location, block.getBlockData().clone()));
                block.setBlockData(data, false);
            }
            if (index >= queue.size()) {
                player.sendMessage(Text.prefixed("&a" + template.displayName() + " &a建造完成！"));
                plugin.quests().onBuildComplete(player, template.id());
                return false;
            }
            return true;
        }

        private BlockData blockDataFor(BlockPlacement placement) {
            BlockData data;
            if (placement.blockData() != null) {
                try {
                    data = Bukkit.createBlockData(placement.blockData());
                } catch (IllegalArgumentException e) {
                    data = placement.material().createBlockData();
                }
            } else {
                data = placement.material().createBlockData();
            }
            StructureRotation rotation = switch (Math.floorMod(quarterTurns, 4)) {
                case 1 -> StructureRotation.CLOCKWISE_90;
                case 2 -> StructureRotation.CLOCKWISE_180;
                case 3 -> StructureRotation.COUNTERCLOCKWISE_90;
                default -> StructureRotation.NONE;
            };
            if (rotation != StructureRotation.NONE) data.rotate(rotation);
            return data;
        }

        void rollback() {
            aborted = true;
            for (int i = snapshot.size() - 1; i >= 0; i--) {
                Map.Entry<Location, BlockData> entry = snapshot.get(i);
                entry.getKey().getBlock().setBlockData(entry.getValue(), false);
            }
            snapshot.clear();
            if (!paidCost.isEmpty()) refundMaterials(player, paidCost);
        }
    }
}
