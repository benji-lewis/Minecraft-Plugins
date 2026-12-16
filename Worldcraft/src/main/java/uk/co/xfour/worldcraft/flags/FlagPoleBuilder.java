package uk.co.xfour.worldcraft.flags;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds a flag pole structure and mounts a flag map on it.
 *
 * <p>The pole stands in the block the player occupies. The flag hangs in an item frame directly above the pole,
 * backed by a mount block behind it, and faces back towards the player.</p>
 */
public class FlagPoleBuilder {
    /**
     * Smallest supported pole height.
     */
    public static final int MIN_POLE_HEIGHT = 1;

    /**
     * Largest supported pole height.
     */
    public static final int MAX_POLE_HEIGHT = 16;

    /**
     * Outcome of an attempt to place a flag pole.
     */
    public enum Result {
        /**
         * The pole and flag were placed.
         */
        PLACED,
        /**
         * The required blocks are not free or lie outside the world height.
         */
        NO_SPACE,
        /**
         * Another plugin (for example region protection) denied building here.
         */
        DENIED
    }

    private final Material poleMaterial;
    private final Material mountMaterial;
    private final int poleHeight;

    /**
     * Creates a new builder for flag poles.
     *
     * @param poleMaterial  block material used for the pole
     * @param mountMaterial solid block material used for the mount block
     * @param poleHeight    number of blocks in the pole; clamped to {@link #MIN_POLE_HEIGHT}..{@link #MAX_POLE_HEIGHT}
     */
    public FlagPoleBuilder(Material poleMaterial, Material mountMaterial, int poleHeight) {
        this.poleMaterial = poleMaterial;
        this.mountMaterial = mountMaterial;
        this.poleHeight = clampPoleHeight(poleHeight);
    }

    /**
     * Clamps a configured pole height to the supported range.
     *
     * @param configured configured pole height
     * @return a height between {@link #MIN_POLE_HEIGHT} and {@link #MAX_POLE_HEIGHT}
     */
    public static int clampPoleHeight(int configured) {
        return Math.max(MIN_POLE_HEIGHT, Math.min(MAX_POLE_HEIGHT, configured));
    }

    /**
     * Checks whether a pole and the flag above it fit inside the world's build height.
     *
     * @param baseY      y coordinate of the lowest pole block
     * @param poleHeight number of blocks in the pole
     * @param minHeight  lowest buildable y coordinate (inclusive)
     * @param maxHeight  highest buildable y coordinate (exclusive)
     * @return true if every pole block and the flag block above the pole are inside the build height
     */
    public static boolean fitsWorldHeight(int baseY, int poleHeight, int minHeight, int maxHeight) {
        return baseY >= minHeight && (long) baseY + poleHeight < maxHeight;
    }

    /**
     * Places a flag pole at the player's location.
     *
     * <p>Every block is announced with a {@link BlockPlaceEvent} and the flag with a {@link HangingPlaceEvent};
     * if any of them is cancelled, everything placed so far is undone.</p>
     *
     * @param player  player placing the pole
     * @param mapItem map item to mount on the pole
     * @return the outcome of the placement
     */
    public Result placeFlagPole(Player player, ItemStack mapItem) {
        Block baseBlock = player.getLocation().getBlock();
        World world = baseBlock.getWorld();
        if (!fitsWorldHeight(baseBlock.getY(), poleHeight, world.getMinHeight(), world.getMaxHeight())) {
            return Result.NO_SPACE;
        }
        BlockFace mountDirection = player.getFacing();
        BlockFace flagFacing = mountDirection.getOppositeFace();
        Block flagBlock = baseBlock.getRelative(BlockFace.UP, poleHeight);
        Block mountBlock = flagBlock.getRelative(mountDirection);
        if (!isSpaceClear(baseBlock, flagBlock, mountBlock)) {
            return Result.NO_SPACE;
        }

        List<BlockState> replaced = new ArrayList<>();
        Block against = baseBlock.getRelative(BlockFace.DOWN);
        for (int i = 0; i < poleHeight; i++) {
            Block poleBlock = baseBlock.getRelative(BlockFace.UP, i);
            if (!placeBlock(player, poleBlock, against, poleMaterial, replaced)) {
                return undo(replaced, Result.DENIED);
            }
            against = poleBlock;
        }
        if (!placeBlock(player, mountBlock, against, mountMaterial, replaced)) {
            return undo(replaced, Result.DENIED);
        }

        ItemFrame itemFrame;
        try {
            itemFrame = world.spawn(flagBlock.getLocation(), ItemFrame.class, frame -> {
                frame.setFacingDirection(flagFacing, true);
                frame.setItem(mapItem, false);
            });
        } catch (IllegalArgumentException ex) {
            return undo(replaced, Result.NO_SPACE);
        }
        HangingPlaceEvent placeEvent = new HangingPlaceEvent(itemFrame, player, mountBlock, flagFacing,
                EquipmentSlot.HAND, mapItem);
        Bukkit.getPluginManager().callEvent(placeEvent);
        if (placeEvent.isCancelled()) {
            itemFrame.remove();
            return undo(replaced, Result.DENIED);
        }
        return Result.PLACED;
    }

    private boolean placeBlock(Player player, Block block, Block against, Material material,
                               List<BlockState> replaced) {
        BlockState previous = block.getState();
        replaced.add(previous);
        block.setType(material, false);
        BlockPlaceEvent placeEvent = new BlockPlaceEvent(block, previous, against,
                player.getInventory().getItemInMainHand(), player, true, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(placeEvent);
        return !placeEvent.isCancelled() && placeEvent.canBuild();
    }

    private Result undo(List<BlockState> replaced, Result result) {
        for (int i = replaced.size() - 1; i >= 0; i--) {
            replaced.get(i).update(true, false);
        }
        return result;
    }

    private boolean isSpaceClear(Block baseBlock, Block flagBlock, Block mountBlock) {
        for (int i = 0; i < poleHeight; i++) {
            Block poleBlock = baseBlock.getRelative(BlockFace.UP, i);
            // Grass, snow layers and similar may be replaced by the pole, like a normally placed block would.
            if (!poleBlock.isEmpty() && !poleBlock.isReplaceable()) {
                return false;
            }
        }
        if (!flagBlock.isEmpty() || !mountBlock.isEmpty()) {
            return false;
        }
        Location center = flagBlock.getLocation().add(0.5, 0.5, 0.5);
        return flagBlock.getWorld().getNearbyEntities(center, 0.5, 0.5, 0.5,
                entity -> entity instanceof Hanging).isEmpty();
    }
}
