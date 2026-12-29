package tw.goomyth.mythrpggw.build;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in medieval wood-and-stone templates matching the approved concept art:
 * starter cottage, watchtower and guild hall. Front of each building faces -Z.
 */
public final class BuiltinTemplates {
    private BuiltinTemplates() {
    }

    /** Small helper that overwrites earlier blocks at the same position. */
    private static final class Canvas {
        private final Map<String, BlockPlacement> blocks = new HashMap<>();

        void set(int x, int y, int z, Material material) {
            set(x, y, z, material, null);
        }

        void set(int x, int y, int z, Material material, String blockData) {
            blocks.put(x + "," + y + "," + z, new BlockPlacement(x, y, z, material, blockData));
        }

        void remove(int x, int y, int z) {
            blocks.remove(x + "," + y + "," + z);
        }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material material) {
            for (int x = x1; x <= x2; x++)
                for (int y = y1; y <= y2; y++)
                    for (int z = z1; z <= z2; z++) set(x, y, z, material);
        }

        /** Hollow rectangular walls between y1 and y2 inclusive. */
        void walls(int x1, int z1, int x2, int z2, int y1, int y2, Material material) {
            for (int y = y1; y <= y2; y++) {
                for (int x = x1; x <= x2; x++) {
                    set(x, y, z1, material);
                    set(x, y, z2, material);
                }
                for (int z = z1; z <= z2; z++) {
                    set(x1, y, z, material);
                    set(x2, y, z, material);
                }
            }
        }

        void door(int x, int y, int z, Material material) {
            set(x, y, z, material, "minecraft:" + material.name().toLowerCase()
                    + "[facing=north,half=lower,hinge=left,open=false]");
            set(x, y + 1, z, material, "minecraft:" + material.name().toLowerCase()
                    + "[facing=north,half=upper,hinge=left,open=false]");
        }

        void stairs(int x, int y, int z, Material material, String facing) {
            set(x, y, z, material, "minecraft:" + material.name().toLowerCase()
                    + "[facing=" + facing + ",half=bottom,shape=straight]");
        }

        List<BlockPlacement> build() {
            return new ArrayList<>(blocks.values());
        }
    }

    public static List<BuildTemplate> all() {
        return List.of(cottage(), watchtower(), guildHall());
    }

    /** 7x5 starter cottage with chimney. */
    public static BuildTemplate cottage() {
        Canvas c = new Canvas();
        c.fill(0, 0, 0, 6, 0, 4, Material.COBBLESTONE);
        c.fill(1, 0, 1, 5, 0, 3, Material.OAK_PLANKS);
        c.walls(0, 0, 6, 4, 1, 3, Material.OAK_PLANKS);
        for (int y = 1; y <= 3; y++) {
            c.set(0, y, 0, Material.OAK_LOG);
            c.set(6, y, 0, Material.OAK_LOG);
            c.set(0, y, 4, Material.OAK_LOG);
            c.set(6, y, 4, Material.OAK_LOG);
        }
        c.door(3, 1, 0, Material.OAK_DOOR);
        c.set(1, 2, 0, Material.GLASS_PANE);
        c.set(5, 2, 0, Material.GLASS_PANE);
        c.set(0, 2, 2, Material.GLASS_PANE);
        c.set(6, 2, 2, Material.GLASS_PANE);
        c.set(3, 2, 4, Material.GLASS_PANE);
        // Gabled spruce roof, ridge along X.
        for (int x = -0; x <= 6; x++) {
            c.stairs(x, 4, 0, Material.SPRUCE_STAIRS, "south");
            c.stairs(x, 4, 4, Material.SPRUCE_STAIRS, "north");
            c.stairs(x, 5, 1, Material.SPRUCE_STAIRS, "south");
            c.stairs(x, 5, 3, Material.SPRUCE_STAIRS, "north");
            c.set(x, 6, 2, Material.SPRUCE_PLANKS);
        }
        for (int y = 4; y <= 5; y++) {
            c.set(0, y, 2, Material.OAK_PLANKS);
            c.set(6, y, 2, Material.OAK_PLANKS);
            c.set(0, y, 1, Material.OAK_PLANKS);
            c.set(0, y, 3, Material.OAK_PLANKS);
            c.set(6, y, 1, Material.OAK_PLANKS);
            c.set(6, y, 3, Material.OAK_PLANKS);
        }
        // Chimney and interior.
        c.fill(5, 4, 3, 5, 7, 3, Material.COBBLESTONE);
        c.set(1, 1, 3, Material.CRAFTING_TABLE);
        c.set(2, 1, 3, Material.FURNACE);
        c.set(5, 1, 1, Material.CHEST);
        c.set(3, 3, 2, Material.LANTERN, "minecraft:lantern[hanging=true]");
        c.set(2, 1, 0, Material.LANTERN);
        return new BuildTemplate("cottage", "&a新手小屋", "橡木牆、鵝卵石地基與煙囪的新手住所。",
                7, 8, 5, c.build());
    }

    /** 7x7 stone watchtower with balcony and banner. */
    public static BuildTemplate watchtower() {
        Canvas c = new Canvas();
        c.fill(0, 0, 0, 6, 0, 6, Material.COBBLESTONE);
        c.walls(1, 1, 5, 5, 1, 10, Material.STONE_BRICKS);
        for (int y = 1; y <= 10; y++) {
            c.set(1, y, 1, Material.COBBLESTONE);
            c.set(5, y, 1, Material.COBBLESTONE);
            c.set(1, y, 5, Material.COBBLESTONE);
            c.set(5, y, 5, Material.COBBLESTONE);
        }
        c.door(3, 1, 1, Material.SPRUCE_DOOR);
        c.set(3, 4, 1, Material.GLASS_PANE);
        c.set(3, 7, 1, Material.GLASS_PANE);
        c.set(1, 5, 3, Material.GLASS_PANE);
        c.set(5, 5, 3, Material.GLASS_PANE);
        c.set(3, 6, 5, Material.GLASS_PANE);
        // Interior floors and ladder.
        c.fill(2, 5, 2, 4, 5, 4, Material.SPRUCE_PLANKS);
        c.remove(4, 5, 4);
        c.fill(2, 10, 2, 4, 10, 4, Material.SPRUCE_PLANKS);
        c.remove(4, 10, 4);
        for (int y = 1; y <= 10; y++) {
            c.set(4, y, 4, Material.LADDER, "minecraft:ladder[facing=north]");
        }
        // Balcony ring at y=8.
        for (int x = 0; x <= 6; x++) {
            c.set(x, 8, 0, Material.SPRUCE_PLANKS);
            c.set(x, 8, 6, Material.SPRUCE_PLANKS);
            c.set(x, 9, 0, Material.SPRUCE_FENCE);
            c.set(x, 9, 6, Material.SPRUCE_FENCE);
        }
        for (int z = 0; z <= 6; z++) {
            c.set(0, 8, z, Material.SPRUCE_PLANKS);
            c.set(6, 8, z, Material.SPRUCE_PLANKS);
            c.set(0, 9, z, Material.SPRUCE_FENCE);
            c.set(6, 9, z, Material.SPRUCE_FENCE);
        }
        // Crenellated top.
        c.walls(1, 1, 5, 5, 11, 11, Material.STONE_BRICKS);
        for (int x = 1; x <= 5; x += 2) {
            c.set(x, 12, 1, Material.STONE_BRICK_WALL);
            c.set(x, 12, 5, Material.STONE_BRICK_WALL);
        }
        for (int z = 1; z <= 5; z += 2) {
            c.set(1, 12, z, Material.STONE_BRICK_WALL);
            c.set(5, 12, z, Material.STONE_BRICK_WALL);
        }
        c.set(3, 6, 0, Material.RED_WALL_BANNER, "minecraft:red_wall_banner[facing=north]");
        c.set(2, 1, 0, Material.LANTERN);
        c.set(4, 1, 0, Material.LANTERN);
        c.set(3, 11, 3, Material.LANTERN);
        c.set(2, 1, 4, Material.CHEST);
        return new BuildTemplate("watchtower", "&7瞭望塔", "石磚塔身、木造陽台與公會旗幟的防禦塔。",
                7, 13, 7, c.build());
    }

    /** 11x9 guild hall with timber frame and banners. */
    public static BuildTemplate guildHall() {
        Canvas c = new Canvas();
        c.fill(0, 0, 0, 10, 0, 8, Material.STONE_BRICKS);
        c.fill(1, 0, 1, 9, 0, 7, Material.SPRUCE_PLANKS);
        c.walls(0, 0, 10, 8, 1, 2, Material.STONE_BRICKS);
        c.walls(0, 0, 10, 8, 3, 5, Material.WHITE_CONCRETE);
        // Dark oak timber frame.
        for (int y = 1; y <= 5; y++) {
            for (int x : new int[]{0, 3, 5, 7, 10}) {
                c.set(x, y, 0, Material.DARK_OAK_LOG);
                c.set(x, y, 8, Material.DARK_OAK_LOG);
            }
            for (int z : new int[]{0, 4, 8}) {
                c.set(0, y, z, Material.DARK_OAK_LOG);
                c.set(10, y, z, Material.DARK_OAK_LOG);
            }
        }
        for (int x = 0; x <= 10; x++) {
            c.set(x, 3, 0, Material.DARK_OAK_LOG);
            c.set(x, 3, 8, Material.DARK_OAK_LOG);
        }
        // Double door, steps, tall windows.
        c.door(5, 1, 0, Material.DARK_OAK_DOOR);
        c.remove(5, 3, 0);
        c.set(5, 3, 0, Material.GLASS_PANE);
        for (int x = 4; x <= 6; x++) {
            c.stairs(x, 0, -1 + 1, Material.STONE_BRICK_STAIRS, "south");
        }
        for (int x : new int[]{1, 2, 8, 9}) {
            c.set(x, 2, 0, Material.GLASS_PANE);
            c.set(x, 4, 0, Material.GLASS_PANE);
            c.set(x, 2, 8, Material.GLASS_PANE);
            c.set(x, 4, 8, Material.GLASS_PANE);
        }
        for (int z : new int[]{2, 6}) {
            c.set(0, 3, z, Material.GLASS_PANE);
            c.set(10, 3, z, Material.GLASS_PANE);
        }
        // Gabled dark oak roof, ridge along X.
        for (int x = 0; x <= 10; x++) {
            c.stairs(x, 6, 0, Material.DARK_OAK_STAIRS, "south");
            c.stairs(x, 6, 8, Material.DARK_OAK_STAIRS, "north");
            c.stairs(x, 7, 1, Material.DARK_OAK_STAIRS, "south");
            c.stairs(x, 7, 7, Material.DARK_OAK_STAIRS, "north");
            c.stairs(x, 8, 2, Material.DARK_OAK_STAIRS, "south");
            c.stairs(x, 8, 6, Material.DARK_OAK_STAIRS, "north");
            c.stairs(x, 9, 3, Material.DARK_OAK_STAIRS, "south");
            c.stairs(x, 9, 5, Material.DARK_OAK_STAIRS, "north");
            c.set(x, 10, 4, Material.DARK_OAK_PLANKS);
        }
        for (int y = 6; y <= 9; y++) {
            int inset = y - 6;
            for (int z = inset; z <= 8 - inset; z++) {
                c.set(0, y, z, Material.WHITE_CONCRETE);
                c.set(10, y, z, Material.WHITE_CONCRETE);
            }
        }
        c.set(5, 8, 0, Material.GLASS_PANE);
        // Banners, lanterns, long table inside.
        c.set(3, 4, -0, Material.RED_WALL_BANNER, "minecraft:red_wall_banner[facing=north]");
        c.set(7, 4, 0, Material.RED_WALL_BANNER, "minecraft:red_wall_banner[facing=north]");
        c.set(4, 1, 0, Material.LANTERN);
        c.set(6, 1, 0, Material.LANTERN);
        for (int x = 3; x <= 7; x++) {
            c.set(x, 1, 4, Material.OAK_SLAB, "minecraft:oak_slab[type=top]");
        }
        c.set(3, 1, 3, Material.OAK_STAIRS, "minecraft:oak_stairs[facing=south,half=bottom]");
        c.set(7, 1, 3, Material.OAK_STAIRS, "minecraft:oak_stairs[facing=south,half=bottom]");
        c.set(3, 1, 5, Material.OAK_STAIRS, "minecraft:oak_stairs[facing=north,half=bottom]");
        c.set(7, 1, 5, Material.OAK_STAIRS, "minecraft:oak_stairs[facing=north,half=bottom]");
        c.set(5, 5, 4, Material.LANTERN, "minecraft:lantern[hanging=true]");
        c.set(1, 1, 7, Material.CHEST);
        c.set(9, 1, 7, Material.CHEST);
        return new BuildTemplate("guild-hall", "&6公會大廳", "石磚底座、深色橡木骨架與旗幟的公會主建築。",
                11, 11, 9, c.build());
    }
}
