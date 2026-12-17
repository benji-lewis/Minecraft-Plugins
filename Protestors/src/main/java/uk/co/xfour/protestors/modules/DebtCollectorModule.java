package uk.co.xfour.protestors.modules;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import uk.co.xfour.protestors.util.Vectors;

/**
 * Sends a debt collector zombie after players whose experience level is below a threshold.
 */
public class DebtCollectorModule implements Module, Listener {
    private static final String CONFIG = "modules.debt-collector.";
    private static final double MAX_COLLECTOR_DISTANCE_SQUARED = 64.0 * 64.0;

    private final JavaPlugin plugin;
    private final Map<UUID, UUID> activeCollectors = new HashMap<>();
    private final Random random = new Random();
    private NamespacedKey collectorKey;
    private BukkitTask task;

    /**
     * Creates the module.
     *
     * @param plugin the owning plugin
     */
    public DebtCollectorModule(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void start() {
        collectorKey = new NamespacedKey(plugin, "debt_collector");
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::checkPlayers, 60L, 100L);
    }

    @Override
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        activeCollectors.values().forEach(this::removeCollectorById);
        activeCollectors.clear();
    }

    /**
     * Decides whether a player should currently be chased.
     *
     * @param level the player's experience level
     * @param threshold the configured level below which players are in debt
     * @param gameMode the player's game mode
     * @param dead whether the player is dead
     * @return {@code true} when a collector should be chasing the player
     */
    public static boolean shouldChase(int level, double threshold, GameMode gameMode, boolean dead) {
        if (dead || gameMode == GameMode.CREATIVE || gameMode == GameMode.SPECTATOR) {
            return false;
        }
        return level < threshold;
    }

    private void checkPlayers() {
        double threshold = plugin.getConfig().getDouble(CONFIG + "mock-balance-threshold", 5.0);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (shouldChase(player.getLevel(), threshold, player.getGameMode(), player.isDead())) {
                ensureCollector(player);
            } else {
                removeCollector(player.getUniqueId());
            }
        }
    }

    private void ensureCollector(Player player) {
        UUID existingId = activeCollectors.get(player.getUniqueId());
        if (existingId != null) {
            Entity entity = Bukkit.getEntity(existingId);
            if (entity instanceof Zombie zombie && zombie.isValid() && isNear(zombie, player)) {
                zombie.setTarget(player);
                return;
            }
            // Dead, unloaded, or left behind in another world or far away: replace it.
            removeCollectorById(existingId);
        }
        Location location = player.getLocation().add(Vectors.randomHorizontalOffset(random, 3.0, 6.0));
        Zombie collector = player.getWorld().spawn(location, Zombie.class, spawned -> {
            spawned.customName(Component.text("Debt Collector #" + (random.nextInt(900) + 100), NamedTextColor.RED));
            spawned.setCustomNameVisible(true);
            spawned.setAdult();
            spawned.setCanPickupItems(false);
            spawned.setShouldBurnInDay(false);
            // Not saved to disk, so a crash or restart cannot leave untracked collectors behind.
            spawned.setPersistent(false);
            spawned.getPersistentDataContainer().set(collectorKey, PersistentDataType.BYTE, (byte) 1);
        });
        AttributeInstance followRange = collector.getAttribute(Attribute.FOLLOW_RANGE);
        if (followRange != null) {
            followRange.setBaseValue(40.0);
        }
        collector.setTarget(player);
        activeCollectors.put(player.getUniqueId(), collector.getUniqueId());
    }

    private static boolean isNear(Zombie zombie, Player player) {
        return zombie.getWorld().equals(player.getWorld())
            && zombie.getLocation().distanceSquared(player.getLocation()) <= MAX_COLLECTOR_DISTANCE_SQUARED;
    }

    private void removeCollector(UUID playerId) {
        UUID collectorId = activeCollectors.remove(playerId);
        if (collectorId != null) {
            removeCollectorById(collectorId);
        }
    }

    private void removeCollectorById(UUID collectorId) {
        Entity entity = Bukkit.getEntity(collectorId);
        if (entity != null && !entity.isDead()) {
            entity.remove();
        }
    }

    /**
     * Calls off the collector when its player leaves.
     *
     * @param event the quit event
     */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        removeCollector(event.getPlayer().getUniqueId());
    }
}
