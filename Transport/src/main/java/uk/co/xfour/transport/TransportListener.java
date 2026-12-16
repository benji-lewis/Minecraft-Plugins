package uk.co.xfour.transport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * Handles transport item interactions and the lifecycle of deployed vehicles.
 *
 * <p>Deployed vehicles are tagged in their persistent data container. Flight control and fuel tracking are driven
 * from that tag, so they resume when a vehicle is boarded again after a restart, a chunk reload or a reconnect.</p>
 */
public final class TransportListener implements Listener {
    private static final String TYPE_TRAIN = "train";
    private static final String TYPE_PLANE = "plane";
    private static final String TYPE_CAR = "car";
    private static final String TYPE_SPACESHIP = "spaceship";
    private static final int EXIT_SLOW_FALL_TICKS = 20 * 60;

    private final JavaPlugin plugin;
    private final TransportItemFactory itemFactory;
    private final NamespacedKey vehicleKey;
    private final NamespacedKey fuelKey;
    private final Map<UUID, BukkitTask> flightTasks = new HashMap<>();
    private final Map<UUID, BukkitTask> fuelTasks = new HashMap<>();
    private final UseThrottle throttle = new UseThrottle(2);

    /**
     * Creates a new transport listener.
     *
     * @param plugin the owning plugin
     * @param itemFactory the item factory
     */
    public TransportListener(JavaPlugin plugin, TransportItemFactory itemFactory) {
        this.plugin = plugin;
        this.itemFactory = itemFactory;
        this.vehicleKey = new NamespacedKey(plugin, "transport-vehicle");
        this.fuelKey = new NamespacedKey(plugin, "transport-fuel");
    }

    /**
     * Deploys a transport item when a player right-clicks with it.
     *
     * @param event the interact event
     */
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_AIR) {
            return;
        }
        ItemStack item = event.getItem();
        TransportItemType type = itemFactory.getType(item);
        if (type == null) {
            return;
        }
        event.setCancelled(true);

        Player player = event.getPlayer();
        // One click can raise several interact events; only the first may deploy a vehicle.
        if (!throttle.tryAcquire(player.getUniqueId(), Bukkit.getCurrentTick())) {
            return;
        }
        switch (type) {
            case TRAIN_ENGINE -> spawnTrain(player, event, item);
            case PLANE_FRAME -> spawnPlane(player, item);
            case CAR_CHASSIS -> spawnCar(player, item);
            case RAIL_KIT -> placeRail(player, event, item);
            case SPACESHIP_CORE -> spawnSpaceship(player, item);
            default -> {
            }
        }
    }

    /**
     * Starts flight control or fuel tracking when a player boards a transport vehicle.
     *
     * @param event the vehicle enter event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (event.getEntered() instanceof Player) {
            resumeVehicle(event.getVehicle());
        }
    }

    /**
     * Cushions the fall of a player who leaves a flying vehicle.
     *
     * <p>The vehicle itself is removed by its flight task once it has no pilot. Cars keep their fuel task so the
     * remaining fuel carries over to the next driver.</p>
     *
     * @param event the vehicle exit event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleExit(VehicleExitEvent event) {
        if (event.getExited() instanceof Player player && isFlightVehicle(event.getVehicle())) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, EXIT_SLOW_FALL_TICKS, 0));
        }
    }

    /**
     * Resumes control of the vehicle a player was riding when they last disconnected.
     *
     * @param event the join event
     */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Entity vehicle = player.getVehicle();
            if (player.isOnline() && vehicle != null) {
                resumeVehicle(vehicle);
            }
        });
    }

    /**
     * Releases per-player state when a player disconnects.
     *
     * @param event the quit event
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        throttle.forget(event.getPlayer().getUniqueId());
    }

    /**
     * Cleans up or resumes transport vehicles as their chunk's entities are loaded.
     *
     * @param event the entities load event
     */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        List<Entity> tagged = new ArrayList<>();
        for (Entity entity : event.getEntities()) {
            if (vehicleType(entity) != null) {
                tagged.add(entity);
            }
        }
        if (!tagged.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> tagged.forEach(this::resumeVehicle));
        }
    }

    /**
     * Resumes or cleans up every transport vehicle that is already loaded, for use when the plugin is enabled.
     */
    public void resumeLoadedVehicles() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntitiesByClasses(Boat.class, Horse.class)) {
                resumeVehicle(entity);
            }
        }
    }

    /**
     * Cancels every running vehicle task, for use when the plugin is disabled.
     */
    public void shutdown() {
        flightTasks.values().forEach(BukkitTask::cancel);
        flightTasks.clear();
        fuelTasks.values().forEach(BukkitTask::cancel);
        fuelTasks.clear();
    }

    private void resumeVehicle(Entity entity) {
        String type = vehicleType(entity);
        if (type == null || !entity.isValid()) {
            return;
        }
        if (isFlightVehicle(entity) && entity instanceof Vehicle vehicle) {
            // The flight task removes the vehicle on its first tick if nobody is piloting it.
            startFlightControl(vehicle, TYPE_SPACESHIP.equals(type));
        } else if (TYPE_CAR.equals(type) && entity instanceof Horse horse) {
            startFuelTracking(horse);
        }
    }

    private void spawnTrain(Player player, PlayerInteractEvent event, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.trains.enabled", true)) {
            player.sendMessage("Trains module is disabled.");
            return;
        }
        Location location = resolveRailLocation(player, event);
        if (location == null) {
            player.sendMessage("Train engines must be placed on rails.");
            return;
        }
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        Minecart minecart = world.spawn(location, Minecart.class);
        minecart.customName(Component.text("Train Engine"));
        minecart.setMaxSpeed(TransportTuning.clampSpeed(
                plugin.getConfig().getDouble("modules.trains.default-speed", 0.8)));
        minecart.setSlowWhenEmpty(false);
        storeVehicleType(minecart, TYPE_TRAIN);
        double[] direction = TransportTuning.horizontalDirection(player.getLocation().getYaw());
        minecart.setVelocity(new Vector(direction[0] * 0.3, 0.0, direction[1] * 0.3));
        playConfiguredSound(player, "modules.trains.whistle-sound", "minecraft:entity.villager.yes");
        minecart.addPassenger(player);
        consumeItem(player, item);
    }

    private void spawnPlane(Player player, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.planes.enabled", true)) {
            player.sendMessage("Planes module is disabled.");
            return;
        }
        Location location = player.getLocation();
        int runwayLength = TransportTuning.clampRunwayLength(
                plugin.getConfig().getInt("modules.planes.runway-length", 64));
        if (!isRunwayClear(location, runwayLength)) {
            player.sendMessage("You need a clear runway to deploy the plane frame.");
            return;
        }
        if (spawnFlightVehicle(player, location, "Plane Frame", TYPE_PLANE)) {
            consumeItem(player, item);
        } else {
            player.sendMessage("Unable to deploy the plane frame right now.");
        }
    }

    private void spawnCar(Player player, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.cars.enabled", true)) {
            player.sendMessage("Cars module is disabled.");
            return;
        }
        Location location = player.getLocation();
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        Horse horse = world.spawn(location, Horse.class);
        horse.setTamed(true);
        horse.setOwner(player);
        horse.setAdult();
        horse.setBreed(false);
        horse.getInventory().setSaddle(new ItemStack(Material.SADDLE));
        horse.customName(Component.text("Car Chassis"));
        horse.setCustomNameVisible(true);
        horse.setInvulnerable(true);
        AttributeInstance speed = horse.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) {
            double maxSpeed = TransportTuning.clampSpeed(plugin.getConfig().getDouble("modules.cars.max-speed", 1.2));
            speed.setBaseValue(0.2 * maxSpeed);
        }
        storeVehicleType(horse, TYPE_CAR);
        horse.getPersistentDataContainer().set(fuelKey, PersistentDataType.INTEGER, defaultFuel());
        if (!horse.addPassenger(player)) {
            horse.remove();
            player.sendMessage("Unable to deploy the car chassis right now.");
            return;
        }
        startFuelTracking(horse);
        playConfiguredSound(player, "modules.cars.horn-sound", "minecraft:block.note_block.pling");
        consumeItem(player, item);
    }

    private void spawnSpaceship(Player player, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.spaceships.enabled", true)) {
            player.sendMessage("Spaceships module is disabled.");
            return;
        }
        if (spawnFlightVehicle(player, player.getLocation(), "Spaceship Core", TYPE_SPACESHIP)) {
            consumeItem(player, item);
        } else {
            player.sendMessage("Unable to deploy the spaceship right now.");
        }
    }

    private boolean spawnFlightVehicle(Player player, Location location, String name, String type) {
        World world = location.getWorld();
        if (world == null) {
            return false;
        }
        Entity spawned = world.spawnEntity(location, EntityType.OAK_BOAT);
        if (!(spawned instanceof Boat boat)) {
            spawned.remove();
            return false;
        }
        boat.customName(Component.text(name));
        boat.setGravity(false);
        boat.setInvulnerable(true);
        storeVehicleType(boat, type);
        if (!boat.addPassenger(player)) {
            boat.remove();
            return false;
        }
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 200, 1));
        startFlightControl(boat, TYPE_SPACESHIP.equals(type));
        return true;
    }

    private void placeRail(Player player, PlayerInteractEvent event, ItemStack item) {
        if (!plugin.getConfig().getBoolean("modules.rail-systems.enabled", true)) {
            player.sendMessage("Rail systems module is disabled.");
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked == null) {
            return;
        }
        if (!clicked.getType().isSolid()) {
            player.sendMessage("Rail kits must be used on top of a solid block.");
            return;
        }
        Block target = clicked.getRelative(BlockFace.UP);
        if (!target.getType().isAir()) {
            player.sendMessage("You need an empty block above to place the rail kit.");
            return;
        }
        Material railMaterial = Material.RAIL;
        List<String> railTypes = plugin.getConfig().getStringList("modules.rail-systems.rail-types");
        if (player.isSneaking() && railTypes.stream().anyMatch(type -> type.equalsIgnoreCase("high-speed"))) {
            railMaterial = Material.POWERED_RAIL;
        }
        BlockState previous = target.getState();
        target.setType(railMaterial);
        if (target.getType() != railMaterial) {
            player.sendMessage("The rail kit cannot be placed here.");
            return;
        }
        // Give protection plugins the chance to veto the placement, as they would for a normal block.
        EquipmentSlot hand = event.getHand() == null ? EquipmentSlot.HAND : event.getHand();
        BlockPlaceEvent placeEvent = new BlockPlaceEvent(target, previous, clicked, item, player, true, hand);
        Bukkit.getPluginManager().callEvent(placeEvent);
        if (placeEvent.isCancelled() || !placeEvent.canBuild()) {
            previous.update(true, false);
            return;
        }
        consumeItem(player, item);
    }

    private void consumeItem(Player player, ItemStack item) {
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        item.setAmount(item.getAmount() - 1);
    }

    private Location resolveRailLocation(Player player, PlayerInteractEvent event) {
        Block clicked = event.getClickedBlock();
        if (clicked != null && isRail(clicked.getType())) {
            return clicked.getLocation().add(0.5, 0.1, 0.5);
        }
        Block block = player.getLocation().getBlock();
        if (isRail(block.getType())) {
            return block.getLocation().add(0.5, 0.1, 0.5);
        }
        Block below = block.getRelative(BlockFace.DOWN);
        if (isRail(below.getType())) {
            return below.getLocation().add(0.5, 0.1, 0.5);
        }
        return null;
    }

    private boolean isRail(Material material) {
        return material == Material.RAIL
                || material == Material.POWERED_RAIL
                || material == Material.DETECTOR_RAIL
                || material == Material.ACTIVATOR_RAIL;
    }

    private boolean isRunwayClear(Location location, int length) {
        double[] direction = TransportTuning.horizontalDirection(location.getYaw());
        for (int i = 1; i <= length; i++) {
            Location check = location.clone().add(direction[0] * i, 0.0, direction[1] * i);
            if (!check.getBlock().getType().isAir() || !check.clone().add(0, 1, 0).getBlock().getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    private void startFlightControl(Vehicle vehicle, boolean spaceship) {
        UUID vehicleId = vehicle.getUniqueId();
        if (flightTasks.containsKey(vehicleId)) {
            return;
        }
        World world = vehicle.getWorld();
        String module = spaceship ? "modules.spaceships" : "modules.planes";
        double maxSpeed = TransportTuning.clampSpeed(
                plugin.getConfig().getDouble(module + ".max-speed", spaceship ? 3.2 : 1.6));
        double speedPerTick = maxSpeed / 10.0;
        double targetAltitude = spaceship
                ? TransportTuning.spaceshipAltitude(world.getMinHeight(), world.getMaxHeight(),
                        world.getLogicalHeight())
                : plugin.getConfig().getDouble("modules.planes.cruise-altitude", 120);
        boolean autoClimb = spaceship && plugin.getConfig().getBoolean("modules.spaceships.auto-launch", true);
        boolean autoDock = spaceship
                && plugin.getConfig().getBoolean("modules.spaceships.integration.enable-space-travel", true)
                && plugin.getConfig().getBoolean("modules.spaceships.integration.auto-dock", true)
                && Bukkit.getPluginManager().isPluginEnabled("SpaceTravel");
        BukkitTask task = new BukkitRunnable() {
            private boolean dockingAttempted;

            @Override
            public void run() {
                if (!vehicle.isValid()) {
                    stop();
                    return;
                }
                if (vehicle.getPassengers().isEmpty() || !(vehicle.getPassengers().get(0) instanceof Player pilot)) {
                    stop();
                    vehicle.remove();
                    return;
                }
                Location location = vehicle.getLocation();
                Location view = pilot.getLocation();
                double[] direction = TransportTuning.horizontalDirection(view.getYaw());
                double vertical = TransportTuning.verticalVelocity(view.getPitch(), speedPerTick, location.getY(),
                        targetAltitude, autoClimb);
                vehicle.setVelocity(new Vector(direction[0] * speedPerTick, vertical, direction[1] * speedPerTick));
                if (autoDock && !dockingAttempted && location.getY() >= targetAltitude - 2) {
                    dockingAttempted = true;
                    Location dock = prepareOrbitalDock(vehicle.getWorld(), view);
                    if (dock == null) {
                        pilot.sendMessage("The orbital dock is obstructed. Auto-docking cancelled.");
                        return;
                    }
                    stop();
                    vehicle.eject();
                    vehicle.remove();
                    if (pilot.teleport(dock)) {
                        pilot.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 200, 1));
                        pilot.sendMessage("Spaceship auto-docked with the nearest orbital station.");
                    }
                }
            }

            private void stop() {
                cancel();
                flightTasks.remove(vehicleId);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        flightTasks.put(vehicleId, task);
    }

    /**
     * Builds a small arrival pad above world spawn if needed and returns where to stand on it.
     *
     * @param world the world to dock in
     * @param view the pilot's current location, used to keep their facing
     * @return the arrival location, or {@code null} if the pad is obstructed
     */
    private Location prepareOrbitalDock(World world, Location view) {
        Location spawn = world.getSpawnLocation();
        int y = TransportTuning.dockAltitude(spawn.getBlockY(), world.getMinHeight(), world.getMaxHeight());
        Block floor = world.getBlockAt(spawn.getBlockX(), y, spawn.getBlockZ());
        Block feet = floor.getRelative(BlockFace.UP);
        if (!feet.isPassable() || !feet.getRelative(BlockFace.UP).isPassable()) {
            return null;
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                Block block = floor.getRelative(x, 0, z);
                if (block.getType().isAir()) {
                    block.setType(Material.SMOOTH_QUARTZ);
                }
            }
        }
        Location arrival = feet.getLocation().add(0.5, 0.0, 0.5);
        arrival.setYaw(view.getYaw());
        arrival.setPitch(view.getPitch());
        return arrival;
    }

    private void startFuelTracking(Horse horse) {
        UUID vehicleId = horse.getUniqueId();
        if (fuelTasks.containsKey(vehicleId)) {
            return;
        }
        BukkitTask task = new BukkitRunnable() {
            private Location lastLocation = horse.getLocation();

            @Override
            public void run() {
                if (!horse.isValid()) {
                    cancel();
                    fuelTasks.remove(vehicleId);
                    return;
                }
                Location current = horse.getLocation();
                Location previous = lastLocation;
                lastLocation = current;
                if (horse.getPassengers().isEmpty() || previous.getWorld() != current.getWorld()) {
                    return;
                }
                int fuel = horse.getPersistentDataContainer()
                        .getOrDefault(fuelKey, PersistentDataType.INTEGER, defaultFuel());
                int remaining = TransportTuning.burnFuel(fuel, previous.distanceSquared(current));
                if (remaining != fuel) {
                    horse.getPersistentDataContainer().set(fuelKey, PersistentDataType.INTEGER, remaining);
                }
                if (remaining <= 0) {
                    horse.getPassengers().forEach(
                            passenger -> passenger.sendMessage("Your car is out of fuel and shuts down."));
                    cancel();
                    fuelTasks.remove(vehicleId);
                    horse.remove();
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
        fuelTasks.put(vehicleId, task);
    }

    private int defaultFuel() {
        return Math.max(1, plugin.getConfig().getInt("modules.cars.default-fuel", 100));
    }

    private void storeVehicleType(Entity entity, String type) {
        entity.getPersistentDataContainer().set(vehicleKey, PersistentDataType.STRING, type);
    }

    private String vehicleType(Entity entity) {
        return entity.getPersistentDataContainer().get(vehicleKey, PersistentDataType.STRING);
    }

    private boolean isFlightVehicle(Entity entity) {
        String type = vehicleType(entity);
        return TYPE_PLANE.equals(type) || TYPE_SPACESHIP.equals(type);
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
