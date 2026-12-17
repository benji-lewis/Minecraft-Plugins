package uk.greenparty.structures;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.Bell;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Wall;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;

import java.util.ArrayList;
import java.util.List;

/**
 * A {@link BlockCanvas} that writes a blueprint into a world at a fixed origin.
 *
 * <p>Blocks are placed without physics updates, so nothing pops off or flows while the
 * building is half drawn. Call {@link #finish()} afterwards to join up panes, bars, fences
 * and walls, which would otherwise be left as lone posts.</p>
 */
public final class WorldBlockCanvas extends BlockCanvas {

    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private final World world;
    private final int originX;
    private final int originY;
    private final int originZ;
    private final List<Block> connecting = new ArrayList<>();

    /**
     * Creates a canvas.
     *
     * @param world   the world to build in
     * @param originX world X of the structure centre
     * @param originY world Y of the ground block
     * @param originZ world Z of the structure centre
     */
    public WorldBlockCanvas(World world, int originX, int originY, int originZ) {
        this.world = world;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
    }

    @Override
    protected void place(int x, int y, int z, Material material, BlockShape shape) {
        int worldY = originY + y;
        if (worldY < world.getMinHeight() || worldY >= world.getMaxHeight()) {
            return;
        }
        Block block = world.getBlockAt(originX + x, worldY, originZ + z);
        block.setType(material, false);
        if (material == Material.AIR) {
            return;
        }

        BlockData data = block.getBlockData();
        if (shape.facing() != null) {
            if (data instanceof Directional directional && directional.getFaces().contains(shape.facing())) {
                directional.setFacing(shape.facing());
            } else if (data instanceof Rotatable rotatable) {
                rotatable.setRotation(shape.facing());
            }
        }
        if (shape.axis() != null && data instanceof Orientable orientable
                && orientable.getAxes().contains(shape.axis())) {
            orientable.setAxis(shape.axis());
        }
        if (shape.top() != null) {
            if (data instanceof Slab slab) {
                slab.setType(shape.top() ? Slab.Type.TOP : Slab.Type.BOTTOM);
            } else if (data instanceof Bisected bisected) {
                bisected.setHalf(shape.top() ? Bisected.Half.TOP : Bisected.Half.BOTTOM);
            }
        }
        if (shape.open() != null && data instanceof Openable openable) {
            openable.setOpen(shape.open());
        }
        if (shape.hanging()) {
            if (data instanceof Lantern lantern) {
                lantern.setHanging(true);
            } else if (data instanceof Bell bell) {
                bell.setAttachment(Bell.Attachment.CEILING);
            }
        }
        if (shape.persistent() && data instanceof Leaves leaves) {
            leaves.setPersistent(true);
        }
        block.setBlockData(data, false);

        if (!shape.lines().isEmpty() && block.getState() instanceof Sign sign) {
            SignSide front = sign.getSide(Side.FRONT);
            for (int i = 0; i < Math.min(shape.lines().size(), 4); i++) {
                front.line(i, Component.text(shape.lines().get(i))
                    .color(NamedTextColor.DARK_GREEN)
                    .decoration(TextDecoration.BOLD, true));
            }
            sign.update(true, false);
        }

        if (data instanceof MultipleFacing || data instanceof Wall) {
            connecting.add(block);
        }
    }

    /**
     * Joins panes, bars, fences and walls to their neighbours. Call once after the blueprint
     * has been drawn.
     */
    public void finish() {
        for (Block block : connecting) {
            BlockData data = block.getBlockData();
            Material type = block.getType();
            if (data instanceof MultipleFacing facing) {
                for (BlockFace side : SIDES) {
                    if (facing.getAllowedFaces().contains(side)) {
                        facing.setFace(side, joins(type, block.getRelative(side).getType()));
                    }
                }
                block.setBlockData(facing, false);
            } else if (data instanceof Wall wall) {
                boolean north = joins(type, block.getRelative(BlockFace.NORTH).getType());
                boolean south = joins(type, block.getRelative(BlockFace.SOUTH).getType());
                boolean east = joins(type, block.getRelative(BlockFace.EAST).getType());
                boolean west = joins(type, block.getRelative(BlockFace.WEST).getType());
                wall.setHeight(BlockFace.NORTH, north ? Wall.Height.LOW : Wall.Height.NONE);
                wall.setHeight(BlockFace.SOUTH, south ? Wall.Height.LOW : Wall.Height.NONE);
                wall.setHeight(BlockFace.EAST, east ? Wall.Height.LOW : Wall.Height.NONE);
                wall.setHeight(BlockFace.WEST, west ? Wall.Height.LOW : Wall.Height.NONE);
                boolean straight = (north && south && !east && !west) || (east && west && !north && !south);
                wall.setUp(!straight);
                block.setBlockData(wall, false);
            }
        }
        connecting.clear();
    }

    /** Whether a pane, bar, fence or wall of type {@code self} joins a neighbouring block. */
    private static boolean joins(Material self, Material neighbour) {
        if (neighbour == self || neighbour.isOccluding()) {
            return true;
        }
        if (Tag.FENCES.isTagged(self)) {
            return Tag.WOODEN_FENCES.isTagged(self) && Tag.WOODEN_FENCES.isTagged(neighbour);
        }
        String name = neighbour.name();
        return name.endsWith("GLASS") || name.endsWith("GLASS_PANE") || neighbour == Material.IRON_BARS
            || Tag.WALLS.isTagged(neighbour);
    }
}
