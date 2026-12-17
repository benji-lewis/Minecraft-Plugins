package uk.greenparty.routines.pathing;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.BoundingBox;

import java.util.HashMap;
import java.util.Map;

/**
 * {@link WalkGrid} backed by a loaded Bukkit world.
 *
 * <p>Block lookups are cached for the lifetime of the instance, so create a new grid for each
 * search (blocks may change between ticks). Cells in chunks that are not loaded count as
 * obstructed: the grid never loads or generates a chunk.</p>
 */
public final class WorldWalkGrid implements WalkGrid {

    private static final byte PASSABLE = 0;
    private static final byte SOLID = 1;
    /** Collides, but cannot be stood on (fences and walls are 1.5 blocks tall). */
    private static final byte TALL = 2;
    private static final byte LIQUID = 3;
    private static final byte UNLOADED = 4;

    private final World world;
    private final Map<Long, Byte> cache = new HashMap<>();

    /**
     * Creates a grid over a world.
     *
     * @param world the world to read blocks from
     */
    public WorldWalkGrid(World world) {
        this.world = world;
    }

    @Override
    public boolean canStandAt(int x, int y, int z) {
        return kind(x, y - 1, z) == SOLID && kind(x, y, z) == PASSABLE && kind(x, y + 1, z) == PASSABLE;
    }

    @Override
    public boolean isBlocked(int x, int y, int z) {
        byte kind = kind(x, y, z);
        return kind == SOLID || kind == TALL || kind == UNLOADED;
    }

    /**
     * Returns the exact height a councillor's feet rest at when standing in a cell: the top
     * of the collision shape of the block underneath, which is lower than the cell for slabs,
     * carpets and similar partial blocks.
     *
     * @param x block X
     * @param y block Y of the feet cell
     * @param z block Z
     * @return the Y coordinate for the entity
     */
    public double feetY(int x, int y, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return y;
        }
        BoundingBox box = world.getBlockAt(x, y - 1, z).getBoundingBox();
        if (box.getVolume() <= 0) {
            return y;
        }
        return Math.min(y, box.getMaxY());
    }

    /**
     * Finds the standable cell closest to a position, searching a small box around it.
     *
     * @param x          block X
     * @param y          block Y of the wanted feet cell
     * @param z          block Z
     * @param horizontal how many blocks to search sideways
     * @param vertical   how many blocks to search up and down
     * @return the nearest standable cell, or {@code null} if there is none in range
     */
    public PathNode nearestStandable(int x, int y, int z, int horizontal, int vertical) {
        PathNode wanted = new PathNode(x, y, z);
        PathNode best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -horizontal; dx <= horizontal; dx++) {
            for (int dz = -horizontal; dz <= horizontal; dz++) {
                for (int dy = -vertical; dy <= vertical; dy++) {
                    if (!canStandAt(x + dx, y + dy, z + dz)) continue;
                    PathNode candidate = new PathNode(x + dx, y + dy, z + dz);
                    // Prefer staying in the same column: a spot directly above or below the
                    // wanted cell beats one a block to the side.
                    double distance = Math.abs(dx) + Math.abs(dz) + Math.abs(dy) * 0.4
                        + candidate.distanceTo(wanted) * 0.01;
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    private byte kind(int x, int y, int z) {
        long key = ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFFL);
        Byte cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        byte kind = classify(x, y, z);
        cache.put(key, kind);
        return kind;
    }

    private byte classify(int x, int y, int z) {
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
            return y < world.getMinHeight() ? SOLID : PASSABLE;
        }
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return UNLOADED;
        }
        Block block = world.getBlockAt(x, y, z);
        Material type = block.getType();
        if (type.isAir()) {
            return PASSABLE;
        }
        if (block.isLiquid()) {
            return LIQUID;
        }
        if (Tag.FENCES.isTagged(type) || Tag.WALLS.isTagged(type) || Tag.FENCE_GATES.isTagged(type)) {
            return TALL;
        }
        if (block.isPassable()) {
            // Fire and similar blocks have no collision but should not be walked through.
            return (type == Material.FIRE || type == Material.SOUL_FIRE || type == Material.SWEET_BERRY_BUSH
                || type == Material.POWDER_SNOW) ? TALL : PASSABLE;
        }
        return SOLID;
    }
}
