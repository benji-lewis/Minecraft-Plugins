package uk.greenparty.structures;

import org.bukkit.Axis;
import org.bukkit.block.BlockFace;

import java.util.List;

/**
 * The orientation and state of one block in a {@link StructureBlueprint}, described without
 * any server-backed block data so blueprints can be built and tested without a world.
 *
 * @param facing     the direction the block faces (stairs, signs, banners, barrels), or {@code null}
 * @param axis       the axis of a log, pillar or chain, or {@code null}
 * @param top        {@code true} for an upside-down stair, top slab or top trapdoor,
 *                   {@code false} for the bottom half, {@code null} to keep the default
 * @param open       whether a trapdoor is open, or {@code null} to keep the default
 * @param hanging    whether a lantern or bell hangs from the block above
 * @param persistent whether leaves are kept from decaying
 * @param lines      the text of a sign, top line first; empty for other blocks
 */
public record BlockShape(BlockFace facing, Axis axis, Boolean top, Boolean open, boolean hanging,
                         boolean persistent, List<String> lines) {

    /** A block in its default state. */
    public static final BlockShape NONE = new BlockShape(null, null, null, null, false, false, List.of());

    /**
     * Describes a block that only has a facing.
     *
     * @param facing the direction the block faces
     * @return the shape
     */
    public static BlockShape facing(BlockFace facing) {
        return new BlockShape(facing, null, null, null, false, false, List.of());
    }

    /**
     * Describes a block that only has an axis.
     *
     * @param axis the axis the block lies along
     * @return the shape
     */
    public static BlockShape axis(Axis axis) {
        return new BlockShape(null, axis, null, null, false, false, List.of());
    }
}
