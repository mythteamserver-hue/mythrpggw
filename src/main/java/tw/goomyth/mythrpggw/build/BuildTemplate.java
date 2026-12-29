package tw.goomyth.mythrpggw.build;

import org.bukkit.Material;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** An auto-build template: blocks relative to an origin corner. */
public record BuildTemplate(String id, String displayName, String description,
                            int sizeX, int sizeY, int sizeZ,
                            List<BlockPlacement> blocks) {
    public BuildTemplate {
        blocks = blocks.stream()
                .sorted(Comparator.comparingInt(BlockPlacement::y)
                        .thenComparingInt(BlockPlacement::z)
                        .thenComparingInt(BlockPlacement::x))
                .toList();
    }

    /** Material cost; upper door halves and similar multi-block parts are free. */
    public Map<Material, Integer> cost() {
        Map<Material, Integer> cost = new EnumMap<>(Material.class);
        for (BlockPlacement block : blocks) {
            if (block.blockData() != null && block.blockData().contains("half=upper")) continue;
            cost.merge(block.material(), 1, Integer::sum);
        }
        return cost;
    }

    public int rotatedSizeX(int quarterTurns) {
        return Math.floorMod(quarterTurns, 2) == 0 ? sizeX : sizeZ;
    }

    public int rotatedSizeZ(int quarterTurns) {
        return Math.floorMod(quarterTurns, 2) == 0 ? sizeZ : sizeX;
    }
}
