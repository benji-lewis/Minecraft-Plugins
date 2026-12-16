package uk.co.xfour.spacetravel;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Handles space travel item and launch pad interactions.
 */
public final class SpaceTravelListener implements Listener {
    private static final List<Material> ASTEROID_ORES = List.of(
            Material.ANCIENT_DEBRIS,
            Material.DIAMOND,
            Material.EMERALD,
            Material.GOLD_INGOT,
            Material.AMETHYST_SHARD);
    private static final String DEFAULT_LAUNCH_SOUND = "minecraft:entity.ender_dragon.growl";
    private static final int DOCK_RADIUS = 8;

    private final JavaPlugin plugin;
    private final SpaceTravelItemFactory itemFactory;
    private final NamespacedKey launchPadsKey;
    private final NamespacedKey routeWindowKey;
    private final Map<UUID, Long> launchCooldowns = new HashMap<>();
    private final Map<UUID, Integer> routeUses = new HashMap<>();
    private final UseThrottle throttle = new UseThrottle(2);
    private final Random random = new Random();

    /**
     * Creates a new space travel listener.
     *
     * @param plugin the owning plugin
     * @param itemFactory the item factory
     */
    public SpaceTravelListener(JavaPlugin plugin, SpaceTravelItemFactory itemFactory) {
        this.plugin = plugin;
        this.itemFactory = itemFactory;
        this.launchPadsKey = new NamespacedKey(plugin, "launch-pads");
        this.routeWindowKey = new NamespacedKey(plugin, "route-window");
    }

    /**
     * Activates launch pads and space travel items when a player right-clicks.
     *
     * @param event the interact event
     */
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_AIR) {
            return;
        }
        Player player = event.getPlayer();

        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && isLaunchPad(event.getClickedBlock())) {
            event.setCancelled(true);
            if (acquireUse(player)) {
                activateLaunchPad(player);
            }
            return;
        }

        ItemStack item = event.getItem();
        if (item == null) {
            return;
        }
        SpaceTravelItemType type = itemFactory.getType(item);
        if (type == null) {
            handleSuitRepair(event, item);
            return;
        }
        if (type == SpaceTravelItemType.LAUNCH_PAD) {
            // Placement is left to the server so protection plugins apply; see onBlockPlace.
            return;
        }
        event.setCancelled(true);
        if (!acquireUse(player)) {
            return;
        }

        switch (type) {
            case ORBITAL_PASS -> activateOrbitalPass(player, item);
            case ROUTE_CHART -> activateRouteChart(player, item);
            case SPACE_SUIT_MODULE -> activateSpaceSuit(player, item);
            case ASTEROID_DRILL -> activateAsteroidDrill(player, item);
            default -> {
            }
        }
    }

    /**
     * Registers a launch pad when its beacon item is placed as a block.
     *
     * @param event the block place event
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (block.getType() != SpaceTravelItemType.LAUNCH_PAD.getMaterial()) {
            return;
        }
        if (itemFactory.getType(event.getItemInHand()) != SpaceTravelItemType.LAUNCH_PAD) {
            // A plain block replaces whatever was here, so drop any stale launch pad record.
            setLaunchPad(block, false);
            return;
        }
        if (!plugin.getConfig().getBoolean("modules.launch-pads.enabled", true)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("Launch pads module is disabled.");
            return;
        }
        setLaunchPad(block, true);
    }

    /**
     * Returns the launch pad beacon item when a launch pad is broken.
     *
     * @param event the block break event
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isLaunchPad(block)) {
            return;
        }
        setLaunchPad(block, false);
        event.setDropItems(false);
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                    itemFactory.createItem(SpaceTravelItemType.LAUNCH_PAD));
        }
    }

    /**
     * Keeps launch pads intact when an entity explodes nearby.
     *
     * @param event the explosion event
     */
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isLaunchPad);
    }

    /**
     * Keeps launch pads intact when a block explodes nearby.
     *
     * @param event the explosion event
     */
    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isLaunchPad);
    }

    /**
     * Stops pistons from pushing launch pads away from their recorded position.
     *
     * @param event the piston event
     */
    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isLaunchPad)) {
            event.setCancelled(true);
        }
    }

    /**
     * Stops sticky pistons from pulling launch pads away from their recorded position.
     *
     * @param event the piston event
     */
    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isLaunchPad)) {
            event.setCancelled(true);
        }
    }

    /**
     * Releases per-player state that is no longer needed once a player disconnects.
     *
     * @param event the quit event
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        throttle.forget(playerId);
        Long lastLaunch = launchCooldowns.get(playerId);
        int cooldownSeconds = plugin.getConfig().getInt("modules.launch-pads.cooldown-seconds", 45);
        if (lastLaunch != null && LaunchWindow.remainingCooldownSeconds(
                System.currentTimeMillis() - lastLaunch, cooldownSeconds) == 0) {
            launchCooldowns.remove(playerId);
        }
    }

    private boolean acquireUse(Player player) {
        return throttle.tryAcquire(player.getUniqueId(), Bukkit.getCurrentTick());
    }

    private void activateLaunchPad(Player player) {
        if (!plugin.getConfig().getBoolean("modules.launch-pads.enabled", true)) {
            player.sendMessage("Launch pads module is disabled.");
            return;
        }
        int cooldownSeconds = plugin.getConfig().getInt("modules.launch-pads.cooldown-seconds", 45);
        long now = System.currentTimeMillis();
        Long lastLaunch = launchCooldowns.get(player.getUniqueId());
        if (lastLaunch != null) {
            long remaining = LaunchWindow.remainingCooldownSeconds(now - lastLaunch, cooldownSeconds);
            if (remaining > 0) {
                player.sendMessage("Launch pad recharging. Please wait " + remaining + "s.");
                return;
            }
        }
        launchCooldowns.put(player.getUniqueId(), now);
        player.setVelocity(player.getLocation().getDirection().multiply(0.6).setY(1.8));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 12, 1));
        playConfiguredSound(player, "modules.launch-pads.launch-sound", DEFAULT_LAUNCH_SOUND);
    }

    private void activateOrbitalPass(Player player, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.orbital-stations.enabled", true)) {
            player.sendMessage("Orbital stations module is disabled.");
            return;
        }
        Block dock = getDockBlock(player.getWorld(), player.getUniqueId());
        boolean airlocksRequired = plugin.getConfig().getBoolean("modules.orbital-stations.airlocks-required", true);
        buildDockPlatform(dock, airlocksRequired);
        // Arrive on the platform beside the beacon rather than inside it.
        Block feet = dock.getRelative(1, 1, 0);
        if (!feet.isPassable() || !feet.getRelative(0, 1, 0).isPassable()) {
            player.sendMessage("Your orbital dock is obstructed. Docking aborted.");
            return;
        }
        Location arrival = feet.getLocation().add(0.5, 0.0, 0.5);
        arrival.setYaw(player.getLocation().getYaw());
        arrival.setPitch(player.getLocation().getPitch());
        if (!player.teleport(arrival)) {
            player.sendMessage("Docking failed. Please try again.");
            return;
        }
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 12, 1));
        player.sendMessage("Docking pass accepted. Welcome to the orbital station.");
        consumeItem(player, item);
    }

    private void activateRouteChart(Player player, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.planet-routes.enabled", true)) {
            player.sendMessage("Planet routes module is disabled.");
            return;
        }
        int routeLimit = plugin.getConfig().getInt("modules.planet-routes.route-limit", 12);
        int currentUses = routeUses.getOrDefault(player.getUniqueId(), 0);
        if (currentUses >= routeLimit) {
            player.sendMessage("Route charts are offline. Please wait for the next cycle.");
            return;
        }
        int windowHours = LaunchWindow.normaliseWindowHours(
                plugin.getConfig().getInt("modules.planet-routes.default-window-hours", 24));
        // The window is stored on the player so it survives restarts and needs no cleanup.
        PersistentDataContainer data = player.getPersistentDataContainer();
        long now = System.currentTimeMillis();
        Long nextWindow = data.get(routeWindowKey, PersistentDataType.LONG);
        if (nextWindow != null && now < nextWindow) {
            long minutes = Math.max(1, Duration.ofMillis(nextWindow - now).toMinutes());
            player.sendMessage("Next travel window opens in " + minutes + " minutes.");
            return;
        }
        routeUses.put(player.getUniqueId(), currentUses + 1);
        data.set(routeWindowKey, PersistentDataType.LONG, now + Duration.ofHours(windowHours).toMillis());
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 30, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 30, 0));
        player.sendMessage("Route chart calibrated. Travel window cleared.");
        consumeItem(player, item);
    }

    private void activateSpaceSuit(Player player, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.space-suits.enabled", true)) {
            player.sendMessage("Space suits module is disabled.");
            return;
        }
        int oxygenSeconds = applySuitEffects(player);
        player.sendMessage("Space suit systems online. Oxygen stabilised for " + oxygenSeconds + " seconds.");
        consumeItem(player, item);
    }

    private void handleSuitRepair(PlayerInteractEvent event, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.space-suits.enabled", true)) {
            return;
        }
        String repairItem = plugin.getConfig().getString("modules.space-suits.repair-item", "minecraft:iron_ingot");
        Material material = repairItem == null ? null : Material.matchMaterial(repairItem);
        if (material == null || item.getType() != material) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPotionEffect(PotionEffectType.WATER_BREATHING)) {
            return;
        }
        event.setCancelled(true);
        if (!acquireUse(player)) {
            return;
        }
        applySuitEffects(player);
        player.sendMessage("Space suit repairs complete. Oxygen refreshed.");
        consumeItem(player, item);
    }

    private int applySuitEffects(Player player) {
        int ticks = LaunchWindow.effectTicks(plugin.getConfig().getInt("modules.space-suits.oxygen-seconds", 300));
        player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, ticks, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, ticks, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, ticks, 0));
        return ticks / 20;
    }

    private void activateAsteroidDrill(Player player, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.asteroid-mining.enabled", true)) {
            player.sendMessage("Asteroid mining module is disabled.");
            return;
        }
        Material reward = ASTEROID_ORES.get(random.nextInt(ASTEROID_ORES.size()));
        giveOrDrop(player, new ItemStack(reward, 2));
        double bonusChance = plugin.getConfig().getDouble("modules.asteroid-mining.bonus-ore-chance", 0.35);
        if (random.nextDouble() < bonusChance) {
            giveOrDrop(player, new ItemStack(reward, 1));
            player.sendMessage("Bonus yield secured from the asteroid.");
        }
        player.sendMessage("Asteroid drill recovered " + reward.name().toLowerCase(Locale.ROOT).replace('_', ' ') + ".");
        consumeItem(player, item);
        double hazardRate = plugin.getConfig().getDouble("modules.asteroid-mining.hazard-rate", 0.15);
        if (random.nextDouble() < hazardRate) {
            player.sendMessage("Asteroid debris destabilised your drill!");
            player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 20 * 5, 0));
            player.damage(4.0);
        }
    }

    private void giveOrDrop(Player player, ItemStack stack) {
        player.getInventory().addItem(stack).values()
                .forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
    }

    private boolean isLaunchPad(Block block) {
        if (block.getType() != SpaceTravelItemType.LAUNCH_PAD.getMaterial()) {
            return false;
        }
        int[] positions = block.getChunk().getPersistentDataContainer()
                .get(launchPadsKey, PersistentDataType.INTEGER_ARRAY);
        return LaunchPadIndex.contains(positions, LaunchPadIndex.pack(block.getX(), block.getY(), block.getZ()));
    }

    private void setLaunchPad(Block block, boolean present) {
        Chunk chunk = block.getChunk();
        PersistentDataContainer data = chunk.getPersistentDataContainer();
        int[] positions = data.get(launchPadsKey, PersistentDataType.INTEGER_ARRAY);
        int packed = LaunchPadIndex.pack(block.getX(), block.getY(), block.getZ());
        if (LaunchPadIndex.contains(positions, packed) == present) {
            return;
        }
        int[] updated = present ? LaunchPadIndex.add(positions, packed) : LaunchPadIndex.remove(positions, packed);
        if (updated.length == 0) {
            data.remove(launchPadsKey);
        } else {
            data.set(launchPadsKey, PersistentDataType.INTEGER_ARRAY, updated);
        }
    }

    private Block getDockBlock(World world, UUID playerId) {
        List<Block> docks = buildDockBlocks(world);
        return docks.get(Math.floorMod(playerId.hashCode(), docks.size()));
    }

    private List<Block> buildDockBlocks(World world) {
        int maxDocks = Math.max(1, Math.min(64, plugin.getConfig().getInt("modules.orbital-stations.max-docks", 6)));
        List<Block> docks = new ArrayList<>();
        Location spawn = world.getSpawnLocation();
        int y = LaunchWindow.dockAltitude(spawn.getBlockY(), world.getMinHeight(), world.getMaxHeight());
        for (int i = 0; i < maxDocks; i++) {
            double angle = (2 * Math.PI / maxDocks) * i;
            int x = (int) Math.floor(spawn.getX() + Math.cos(angle) * DOCK_RADIUS);
            int z = (int) Math.floor(spawn.getZ() + Math.sin(angle) * DOCK_RADIUS);
            docks.add(world.getBlockAt(x, y, z));
        }
        return docks;
    }

    private void buildDockPlatform(Block dock, boolean airlocksRequired) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                Block block = dock.getRelative(x, 0, z);
                if (block.getType().isAir()) {
                    block.setType(Material.SMOOTH_QUARTZ);
                }
            }
        }
        Block beacon = dock.getRelative(0, 1, 0);
        if (beacon.getType().isAir()) {
            beacon.setType(Material.SEA_LANTERN);
        }
        if (airlocksRequired) {
            Block airlock = dock.getRelative(0, 1, -2);
            if (airlock.getType().isAir()) {
                airlock.setType(Material.IRON_BARS);
            }
        }
    }

    private void consumeItem(Player player, ItemStack item) {
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        item.setAmount(item.getAmount() - 1);
    }

    private void playConfiguredSound(Player player, String path, String fallback) {
        String raw = plugin.getConfig().getString(path, fallback);
        Key key;
        try {
            key = Key.key(raw == null ? fallback : raw.trim().toLowerCase(Locale.ROOT));
        } catch (InvalidKeyException ex) {
            key = Key.key(fallback);
        }
        player.playSound(net.kyori.adventure.sound.Sound.sound(key,
                net.kyori.adventure.sound.Sound.Source.PLAYER, 1.0f, 1.0f));
    }
}
