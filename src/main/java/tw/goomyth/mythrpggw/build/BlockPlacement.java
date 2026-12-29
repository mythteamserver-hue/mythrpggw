package tw.goomyth.mythrpggw.build;

import org.bukkit.Material;

/** One block of a template, relative to the template origin. */
public record BlockPlacement(int x, int y, int z, Material material, String blockData) {

    /** Rotates coordinates around the origin in 90-degree steps (0-3). */
    public BlockPlacement rotated(int quarterTurns, int sizeX, int sizeZ) {
        return switch (Math.floorMod(quarterTurns, 4)) {
            case 1 -> new BlockPlacement(sizeZ - 1 - z, y, x, material, blockData);
            case 2 -> new BlockPlacement(sizeX - 1 - x, y, sizeZ - 1 - z, material, blockData);
            case 3 -> new BlockPlacement(z, y, sizeX - 1 - x, material, blockData);
            default -> this;
        };
    }
}
