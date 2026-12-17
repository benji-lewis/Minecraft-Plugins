package uk.greenparty.structures;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.List;

/**
 * Something a {@link StructureBlueprint} can draw blocks on.
 *
 * <p>Coordinates are relative to the centre of the structure at ground level: {@code y = 0} is
 * the ground block (which the building's floor replaces), positive {@code x} is east and
 * positive {@code z} is south. The server implementation writes to a world; tests use an
 * in-memory implementation to check that councillors can walk through the result.</p>
 */
public abstract class BlockCanvas {

    /**
     * Places one block.
     *
     * @param x        blocks east of the structure centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the structure centre
     * @param material the block type
     * @param shape    its orientation and state; never {@code null}
     */
    protected abstract void place(int x, int y, int z, Material material, BlockShape shape);

    /**
     * Places a block in its default state.
     *
     * @param x        blocks east of the centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the centre
     * @param material the block type
     */
    public final void set(int x, int y, int z, Material material) {
        place(x, y, z, material, BlockShape.NONE);
    }

    /**
     * Removes whatever is at a position.
     *
     * @param x blocks east of the centre
     * @param y blocks above the ground block
     * @param z blocks south of the centre
     */
    public final void clear(int x, int y, int z) {
        place(x, y, z, Material.AIR, BlockShape.NONE);
    }

    /**
     * Fills a box with one block type. The corners may be given in any order.
     *
     * @param x1       one corner, east
     * @param y1       one corner, up
     * @param z1       one corner, south
     * @param x2       the opposite corner, east
     * @param y2       the opposite corner, up
     * @param z2       the opposite corner, south
     * @param material the block type
     */
    public final void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material material) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    set(x, y, z, material);
                }
            }
        }
    }

    /**
     * Builds the four walls of a rectangular room (no floor, no ceiling).
     *
     * @param x1       west edge
     * @param y1       lowest layer
     * @param z1       north edge
     * @param x2       east edge
     * @param y2       highest layer
     * @param z2       south edge
     * @param material the block type
     */
    public final void walls(int x1, int y1, int z1, int x2, int y2, int z2, Material material) {
        fill(x1, y1, z1, x2, y2, z1, material);
        fill(x1, y1, z2, x2, y2, z2, material);
        fill(x1, y1, z1, x1, y2, z2, material);
        fill(x2, y1, z1, x2, y2, z2, material);
    }

    /**
     * Places a stair block.
     *
     * @param x          blocks east of the centre
     * @param y          blocks above the ground block
     * @param z          blocks south of the centre
     * @param material   a stair material
     * @param facing     the direction the stair climbs towards (its tall side)
     * @param upsideDown whether the stair hangs from the block above
     */
    public final void stairs(int x, int y, int z, Material material, BlockFace facing, boolean upsideDown) {
        place(x, y, z, material, new BlockShape(facing, null, upsideDown, null, false, false, List.of()));
    }

    /**
     * Places a slab.
     *
     * @param x        blocks east of the centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the centre
     * @param material a slab material
     * @param top      whether it is the upper half of the cell
     */
    public final void slab(int x, int y, int z, Material material, boolean top) {
        place(x, y, z, material, new BlockShape(null, null, top, null, false, false, List.of()));
    }

    /**
     * Places a log, pillar or chain along an axis.
     *
     * @param x        blocks east of the centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the centre
     * @param material the block type
     * @param axis     the axis it lies along
     */
    public final void log(int x, int y, int z, Material material, Axis axis) {
        place(x, y, z, material, BlockShape.axis(axis));
    }

    /**
     * Places a block that faces a direction (lectern, banner, barrel, lightning rod, piston).
     *
     * @param x        blocks east of the centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the centre
     * @param material the block type
     * @param facing   the direction it faces
     */
    public final void directional(int x, int y, int z, Material material, BlockFace facing) {
        place(x, y, z, material, BlockShape.facing(facing));
    }

    /**
     * Places a trapdoor.
     *
     * @param x        blocks east of the centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the centre
     * @param material a trapdoor material
     * @param facing   the side its hinge is on
     * @param top      whether it sits in the upper half of the cell
     * @param open     whether it stands open
     */
    public final void trapdoor(int x, int y, int z, Material material, BlockFace facing, boolean top, boolean open) {
        place(x, y, z, material, new BlockShape(facing, null, top, open, false, false, List.of()));
    }

    /**
     * Places an oak wall sign.
     *
     * @param x      blocks east of the centre
     * @param y      blocks above the ground block
     * @param z      blocks south of the centre
     * @param facing the direction the text faces; the block behind it must be solid
     * @param lines  up to four lines of text
     */
    public final void sign(int x, int y, int z, BlockFace facing, String... lines) {
        place(x, y, z, Material.OAK_WALL_SIGN,
            new BlockShape(facing, null, null, null, false, false, List.of(lines)));
    }

    /**
     * Places a lantern or bell that hangs from the block above.
     *
     * @param x        blocks east of the centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the centre
     * @param material {@code LANTERN}, {@code SOUL_LANTERN} or {@code BELL}
     */
    public final void hang(int x, int y, int z, Material material) {
        place(x, y, z, material, new BlockShape(null, null, null, null, true, false, List.of()));
    }

    /**
     * Places leaves that never decay.
     *
     * @param x        blocks east of the centre
     * @param y        blocks above the ground block
     * @param z        blocks south of the centre
     * @param material a leaves material
     */
    public final void leaves(int x, int y, int z, Material material) {
        place(x, y, z, material, new BlockShape(null, null, null, null, false, true, List.of()));
    }

    /**
     * Builds one square ring of a hipped roof out of stairs that climb towards the centre,
     * with slabs on the four corners.
     *
     * @param y      the layer
     * @param half   distance from the centre to the ring
     * @param stairs the stair material
     * @param corner the slab material for the corners
     */
    public final void roofRing(int y, int half, Material stairs, Material corner) {
        for (int t = -half + 1; t <= half - 1; t++) {
            stairs(t, y, -half, stairs, BlockFace.SOUTH, false);
            stairs(t, y, half, stairs, BlockFace.NORTH, false);
            stairs(-half, y, t, stairs, BlockFace.EAST, false);
            stairs(half, y, t, stairs, BlockFace.WEST, false);
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                slab(sx * half, y, sz * half, corner, false);
            }
        }
    }
}
