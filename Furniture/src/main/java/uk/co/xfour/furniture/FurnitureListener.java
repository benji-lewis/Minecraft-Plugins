package uk.co.xfour.furniture;

import java.util.Iterator;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.PistonMoveReaction;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Handles furniture placement, removal and protection of placed furniture.
 *
 * <p>Placed block furniture is remembered in the chunk's persistent data, wall decor in the persistent data of its
 * item frame. Every way of destroying furniture that this listener handles returns the furniture item instead of
 * the plain vanilla drop.</p>
 */
public final class FurnitureListener implements Listener {
    private final JavaPlugin plugin;
    private final FurnitureItemFactory itemFactory;
    private final NamespacedKey placedKey;
    private final NamespacedKey moduleKey;

    /**
     * Creates a new furniture listener.
     *
     * @param plugin the owning plugin
     * @param itemFactory the item factory
     */
    public FurnitureListener(JavaPlugin plugin, FurnitureItemFactory itemFactory) {
        this.plugin = plugin;
        this.itemFactory = itemFactory;
        this.placedKey = new NamespacedKey(plugin, "furniture-placed");
        this.moduleKey = new NamespacedKey(plugin, "furniture-module");
    }

    /**
     * Places furniture when a player right-clicks a block with a furniture item in either hand.
     *
     * @param event the interact event
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Block clickedBlock = event.getClickedBlock();
        EquipmentSlot hand = event.getHand();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || clickedBlock == null || hand == null) {
            return;
        }
        ItemStack item = event.getItem();
        String itemKey = itemFactory.getItemKey(item);
        if (itemKey == null) {
            return;
        }
        Player player = event.getPlayer();
        // Never let vanilla place the raw block: it would turn the furniture item into an untracked plain block.
        boolean deniedByOtherPlugin = event.useItemInHand() == Event.Result.DENY
                || event.useInteractedBlock() == Event.Result.DENY;
        event.setCancelled(true);
        if (deniedByOtherPlugin) {
            return;
        }
        if (hand == EquipmentSlot.OFF_HAND
                && itemFactory.getItemKey(player.getInventory().getItemInMainHand()) != null) {
            // The main hand already handled this click.
            return;
        }
        FurnitureItemDefinition definition = itemFactory.getDefinition(itemKey);
        if (definition == null) {
            player.sendMessage("This furniture item is missing definition data.");
            return;
        }
        if (!itemFactory.isModuleEnabled(definition.module().getKey())) {
            player.sendMessage("That furniture module is disabled.");
            return;
        }
        boolean placed = definition.placementStyle() == FurniturePlacementStyle.WALL_DECOR
                ? placeWallDecor(player, clickedBlock, event.getBlockFace(), item, hand, definition)
                : placeBlock(player, clickedBlock, event.getBlockFace(), item, hand, definition);
        if (placed && player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
    }

    /**
     * Returns the furniture item when a player breaks placed block furniture.
     *
     * @param event the block break event
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        FurnitureItemDefinition definition = takePlacedFurniture(block);
        if (definition == null) {
            return;
        }
        event.setDropItems(false);
        removeFurnitureBlock(block, definition, event.getPlayer().getGameMode() != GameMode.CREATIVE);
    }

    /**
     * Forgets stale furniture data when any block is placed at a position.
     *
     * @param event the block place event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        block.getChunk().getPersistentDataContainer().remove(blockKey(block));
    }

    /**
     * Drops furniture items instead of plain blocks when an entity explosion destroys furniture.
     *
     * @param event the explosion event
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        handleExplosion(event.blockList());
    }

    /**
     * Drops furniture items instead of plain blocks when a block explosion destroys furniture.
     *
     * @param event the explosion event
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        handleExplosion(event.blockList());
    }

    /**
     * Stops pistons from moving or crushing placed furniture, which would detach it from its stored data.
     *
     * @param event the piston event
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (pistonAffectsFurniture(event.getBlock(), event.getBlocks(), event.getDirection())) {
            event.setCancelled(true);
        }
    }

    /**
     * Stops sticky pistons from moving or crushing placed furniture.
     *
     * @param event the piston event
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (pistonAffectsFurniture(null, event.getBlocks(), event.getDirection())) {
            event.setCancelled(true);
        }
    }

    /**
     * Stops dispensers from placing shulker-box based furniture items as plain, untracked shulker boxes.
     *
     * @param event the dispense event
     */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        ItemStack item = event.getItem();
        if (Tag.SHULKER_BOXES.isTagged(item.getType()) && itemFactory.getItemKey(item) != null) {
            event.setCancelled(true);
        }
    }

    /**
     * Returns the furniture item when wall decor is broken, whatever the cause.
     *
     * @param event the hanging break event
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        Entity remover = event instanceof HangingBreakByEntityEvent byEntity ? byEntity.getRemover() : null;
        if (removeWallDecor(event.getEntity(), remover)) {
            event.setCancelled(true);
        }
    }

    /**
     * Treats damage to wall decor as breaking it, so the displayed item cannot be knocked out of its frame.
     *
     * @param event the damage event
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWallDecorDamage(EntityDamageEvent event) {
        Entity damager = event instanceof EntityDamageByEntityEvent byEntity ? byEntity.getDamager() : null;
        if (removeWallDecor(event.getEntity(), damager)) {
            event.setCancelled(true);
        }
    }

    private boolean placeBlock(Player player, Block clickedBlock, BlockFace face, ItemStack item, EquipmentSlot hand,
                               FurnitureItemDefinition definition) {
        Block target = clickedBlock.getRelative(face);
        World world = target.getWorld();
        if (target.getY() < world.getMinHeight() || target.getY() >= world.getMaxHeight() || !target.isEmpty()) {
            player.sendMessage("You need empty space to place furniture.");
            return false;
        }
        BlockData data = orientBlockData(definition.placedMaterial().createBlockData(), player, face);
        if (!target.canPlace(data)) {
            player.sendMessage("That furniture cannot be placed here.");
            return false;
        }
        BlockState replaced = target.getState();
        target.setBlockData(data);
        BlockPlaceEvent placeEvent = new BlockPlaceEvent(target, replaced, clickedBlock, item, player, true, hand);
        plugin.getServer().getPluginManager().callEvent(placeEvent);
        if (placeEvent.isCancelled() || !placeEvent.canBuild()) {
            replaced.update(true, false);
            return false;
        }
        target.getChunk().getPersistentDataContainer()
                .set(blockKey(target), PersistentDataType.STRING, definition.key());
        return true;
    }

    private boolean placeWallDecor(Player player, Block clickedBlock, BlockFace face, ItemStack item,
                                   EquipmentSlot hand, FurnitureItemDefinition definition) {
        if (face == BlockFace.UP || face == BlockFace.DOWN) {
            player.sendMessage("Wall decor must be placed on the side of a block.");
            return false;
        }
        Block target = clickedBlock.getRelative(face);
        Location center = target.getLocation().add(0.5, 0.5, 0.5);
        boolean occupied = !target.getWorld().getNearbyEntities(center, 0.5, 0.5, 0.5,
                entity -> entity instanceof Hanging).isEmpty();
        if (!clickedBlock.getType().isSolid() || !target.isEmpty() || occupied) {
            player.sendMessage("Wall decor needs a solid wall with empty space in front of it.");
            return false;
        }
        ItemFrame frame;
        try {
            frame = target.getWorld().spawn(target.getLocation(), ItemFrame.class, spawned -> {
                spawned.setFacingDirection(face, true);
                spawned.setVisible(false);
                spawned.setItem(new ItemStack(definition.placedMaterial()), false);
                PersistentDataContainer container = spawned.getPersistentDataContainer();
                container.set(placedKey, PersistentDataType.STRING, definition.key());
                container.set(moduleKey, PersistentDataType.STRING, definition.module().getKey());
            });
        } catch (IllegalArgumentException ex) {
            player.sendMessage("Wall decor needs a solid wall with empty space in front of it.");
            return false;
        }
        HangingPlaceEvent placeEvent = new HangingPlaceEvent(frame, player, clickedBlock, face, hand, item);
        plugin.getServer().getPluginManager().callEvent(placeEvent);
        if (placeEvent.isCancelled()) {
            frame.remove();
            return false;
        }
        return true;
    }

    private BlockData orientBlockData(BlockData data, Player player, BlockFace clickedFace) {
        BlockFace playerFacing = player.getFacing();
        if (data instanceof Stairs stairs) {
            stairs.setFacing(playerFacing);
            stairs.setHalf(Stairs.Half.BOTTOM);
        } else if (data instanceof Directional directional) {
            // Stairs and campfires point away from the player like in vanilla; everything else shows its front.
            BlockFace facing = data instanceof Campfire ? playerFacing : playerFacing.getOppositeFace();
            if (directional.getFaces().contains(facing)) {
                directional.setFacing(facing);
            }
        }
        if (data instanceof Rotatable rotatable) {
            rotatable.setRotation(playerFacing.getOppositeFace());
        }
        if (data instanceof Slab slab) {
            slab.setType(Slab.Type.BOTTOM);
        }
        if (data instanceof Lantern lantern) {
            lantern.setHanging(clickedFace == BlockFace.DOWN);
        }
        return data;
    }

    /**
     * Looks up and forgets the furniture stored for a block.
     *
     * @return the definition if the block really still is that piece of furniture, otherwise null
     */
    private FurnitureItemDefinition takePlacedFurniture(Block block) {
        FurnitureItemDefinition definition = getPlacedFurniture(block);
        block.getChunk().getPersistentDataContainer().remove(blockKey(block));
        return definition;
    }

    private FurnitureItemDefinition getPlacedFurniture(Block block) {
        String itemKey = block.getChunk().getPersistentDataContainer().get(blockKey(block), PersistentDataType.STRING);
        if (itemKey == null) {
            return null;
        }
        FurnitureItemDefinition definition = itemFactory.getDefinition(itemKey);
        // Stale data (the block was replaced or removed without us noticing) must not turn into a furniture item.
        if (definition == null || definition.placedMaterial() != block.getType()) {
            return null;
        }
        return definition;
    }

    private void removeFurnitureBlock(Block block, FurnitureItemDefinition definition, boolean dropItem) {
        Location location = block.getLocation();
        if (block.getState(false) instanceof ShulkerBox shulkerBox) {
            // Shulker boxes keep their contents inside the dropped item, which is replaced by the furniture item.
            for (ItemStack content : shulkerBox.getInventory().getContents()) {
                if (content != null && !content.getType().isAir()) {
                    block.getWorld().dropItemNaturally(location, content);
                }
            }
            shulkerBox.getInventory().clear();
        }
        block.setType(Material.AIR);
        if (dropItem) {
            block.getWorld().dropItemNaturally(location, itemFactory.createItem(definition));
        }
    }

    private void handleExplosion(List<Block> blocks) {
        Iterator<Block> iterator = blocks.iterator();
        while (iterator.hasNext()) {
            Block block = iterator.next();
            FurnitureItemDefinition definition = takePlacedFurniture(block);
            if (definition != null) {
                iterator.remove();
                removeFurnitureBlock(block, definition, true);
            }
        }
    }

    private boolean pistonAffectsFurniture(Block pistonBlock, List<Block> movedBlocks, BlockFace direction) {
        if (pistonBlock != null && isCrushableFurniture(pistonBlock.getRelative(direction))) {
            return true;
        }
        for (Block moved : movedBlocks) {
            if (getPlacedFurniture(moved) != null || isCrushableFurniture(moved.getRelative(direction))) {
                return true;
            }
        }
        return false;
    }

    private boolean isCrushableFurniture(Block block) {
        return block.getPistonMoveReaction() == PistonMoveReaction.BREAK && getPlacedFurniture(block) != null;
    }

    private boolean removeWallDecor(Entity entity, Entity remover) {
        if (!(entity instanceof ItemFrame frame)) {
            return false;
        }
        String itemKey = frame.getPersistentDataContainer().get(placedKey, PersistentDataType.STRING);
        FurnitureItemDefinition definition = itemFactory.getDefinition(itemKey);
        if (definition == null) {
            return false;
        }
        frame.remove();
        if (!(remover instanceof Player player) || player.getGameMode() != GameMode.CREATIVE) {
            frame.getWorld().dropItemNaturally(frame.getLocation(), itemFactory.createItem(definition));
        }
        return true;
    }

    private NamespacedKey blockKey(Block block) {
        return new NamespacedKey(plugin, FurnitureRegistry.blockKeyName(block.getX(), block.getY(), block.getZ()));
    }
}
