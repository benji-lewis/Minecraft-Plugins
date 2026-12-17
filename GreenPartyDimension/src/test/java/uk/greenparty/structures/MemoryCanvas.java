package uk.greenparty.structures;

import org.bukkit.Material;
import uk.greenparty.routines.pathing.PathNode;
import uk.greenparty.routines.pathing.WalkGrid;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * An in-memory {@link BlockCanvas} that doubles as a {@link WalkGrid}, so a blueprint can be
 * built and walked through without a server.
 *
 * <p>Everything at or below {@code y = 0} that the blueprint did not draw is flat ground;
 * everything above is air. Walkability is judged more strictly than the live
 * {@code WorldWalkGrid} does: panes, bars and chains count as tall obstacles, and every block
 * that is not known to be free of collision counts as solid.</p>
 */
final class MemoryCanvas extends BlockCanvas implements WalkGrid {

    /** Blocks without a collision box that a councillor can stand in. */
    private static final Set<Material> NO_COLLISION = EnumSet.of(
        Material.DANDELION, Material.POPPY, Material.AZURE_BLUET, Material.OXEYE_DAISY, Material.FERN,
        Material.CORNFLOWER, Material.SHORT_GRASS, Material.SPORE_BLOSSOM);

    private final Map<PathNode, Material> blocks = new HashMap<>();

    @Override
    protected void place(int x, int y, int z, Material material, BlockShape shape) {
        blocks.put(new PathNode(x, y, z), material);
    }

    Map<PathNode, Material> blocks() {
        return Collections.unmodifiableMap(blocks);
    }

    Material at(int x, int y, int z) {
        Material placed = blocks.get(new PathNode(x, y, z));
        if (placed != null) {
            return placed;
        }
        return y <= 0 ? Material.GRASS_BLOCK : Material.AIR;
    }

    private enum Kind { PASSABLE, SOLID, TALL, LIQUID }

    private Kind kind(int x, int y, int z) {
        Material material = at(x, y, z);
        String name = material.name();
        if (material == Material.AIR) {
            return Kind.PASSABLE;
        }
        if (material == Material.WATER || material == Material.LAVA) {
            return Kind.LIQUID;
        }
        if (name.endsWith("_FENCE") || name.endsWith("_FENCE_GATE") || name.endsWith("_WALL")
                || name.endsWith("_PANE") || material == Material.IRON_BARS || material == Material.CHAIN) {
            return Kind.TALL;
        }
        if (name.startsWith("POTTED_")) {
            return Kind.SOLID;
        }
        if (name.endsWith("_SIGN") || name.endsWith("_BANNER") || name.endsWith("_SAPLING")
                || NO_COLLISION.contains(material)) {
            return Kind.PASSABLE;
        }
        return Kind.SOLID;
    }

    @Override
    public boolean canStandAt(int x, int y, int z) {
        return kind(x, y - 1, z) == Kind.SOLID && kind(x, y, z) == Kind.PASSABLE
            && kind(x, y + 1, z) == Kind.PASSABLE;
    }

    @Override
    public boolean isBlocked(int x, int y, int z) {
        Kind kind = kind(x, y, z);
        return kind == Kind.SOLID || kind == Kind.TALL;
    }
}
