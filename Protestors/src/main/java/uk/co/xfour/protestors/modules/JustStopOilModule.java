package uk.co.xfour.protestors.modules;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import uk.co.xfour.protestors.util.Chance;
import uk.co.xfour.protestors.util.Vectors;

/**
 * Spawns Just Stop Oil protesters when players pour lava, and makes them flee when attacked.
 */
public class JustStopOilModule implements Module, Listener {
    private static final String CONFIG = "modules.just-stop-oil.";
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final double FLEE_SPEED = 0.35;
    private static final double FLEE_VELOCITY = 0.6;

    private final JavaPlugin plugin;
    private final Random random = new Random();
    private final Set<UUID> protesters = new HashSet<>();
    private NamespacedKey protesterKey;
    private NamespacedKey fleeingKey;

    /**
     * Creates the module.
     *
     * @param plugin the owning plugin
     */
    public JustStopOilModule(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void start() {
        protesterKey = new NamespacedKey(plugin, "jso_protester");
        fleeingKey = new NamespacedKey(plugin, "jso_fleeing");
    }

    @Override
    public void stop() {
        for (UUID id : protesters) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                entity.remove();
            }
        }
        protesters.clear();
    }

    /**
     * Possibly spawns a protester next to a player who has just poured lava.
     *
     * @param event the bucket event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLavaPlaced(PlayerBucketEmptyEvent event) {
        if (event.getBucket() != Material.LAVA_BUCKET) {
            return;
        }
        if (!Chance.roll(random, plugin.getConfig().getDouble(CONFIG + "spawn-chance", 0.35))) {
            return;
        }
        // Spawn beside the player rather than on the clicked block, which is now full of lava.
        Location base = event.getPlayer().getLocation().add(Vectors.randomHorizontalOffset(random, 1.0, 2.5));
        Villager villager = base.getWorld().spawn(base, Villager.class, spawned -> {
            spawned.customName(Component.text("Just Stop Oil Protester", NamedTextColor.GOLD));
            spawned.setCustomNameVisible(true);
            spawned.setAdult();
            // Not saved to disk, so protesters cannot outlive their despawn timers across a restart.
            spawned.setPersistent(false);
            spawned.getPersistentDataContainer().set(protesterKey, PersistentDataType.BYTE, (byte) 1);
        });
        protesters.add(villager.getUniqueId());
        scheduleRemoval(villager, plugin.getConfig().getLong(CONFIG + "max-lifetime-ticks", 2400L));
        shout(villager);
    }

    /**
     * Stops players trading with protesters.
     *
     * @param event the interaction event
     */
    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof Villager villager && isProtester(villager)) {
            event.setCancelled(true);
        }
    }

    /**
     * Makes an attacked protester run away and despawn shortly afterwards.
     *
     * @param event the damage event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Villager villager) || !isProtester(villager) || isFleeing(villager)) {
            return;
        }
        villager.getPersistentDataContainer().set(fleeingKey, PersistentDataType.BYTE, (byte) 1);
        LivingEntity attacker = resolveAttacker(event.getDamager());
        if (attacker != null && attacker.getWorld().equals(villager.getWorld())) {
            Vector direction = Vectors.horizontalAwayFrom(villager.getLocation().toVector(),
                attacker.getLocation().toVector(), random);
            villager.setVelocity(direction.multiply(FLEE_VELOCITY).setY(0.2));
        }
        AttributeInstance speed = villager.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) {
            speed.setBaseValue(FLEE_SPEED);
        }
        scheduleRemoval(villager, plugin.getConfig().getLong(CONFIG + "despawn-ticks", 300L));
    }

    private void scheduleRemoval(Villager villager, long delayTicks) {
        UUID id = villager.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            protesters.remove(id);
            if (villager.isValid()) {
                villager.remove();
            }
        }, Math.max(1L, delayTicks));
    }

    private boolean isProtester(Villager villager) {
        return villager.getPersistentDataContainer().has(protesterKey, PersistentDataType.BYTE);
    }

    private boolean isFleeing(Villager villager) {
        return villager.getPersistentDataContainer().has(fleeingKey, PersistentDataType.BYTE);
    }

    private LivingEntity resolveAttacker(Entity damager) {
        if (damager instanceof LivingEntity living) {
            return living;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    private void shout(Villager villager) {
        List<String> messages = plugin.getConfig().getStringList(CONFIG + "messages");
        if (messages.isEmpty()) {
            return;
        }
        Component line = LEGACY.deserialize(plugin.getConfig().getString(CONFIG + "prefix", "&6[JSO]"))
            .append(Component.space())
            .append(LEGACY.deserialize(messages.get(random.nextInt(messages.size()))));
        double radius = plugin.getConfig().getDouble(CONFIG + "radius", 16.0);
        for (Player player : villager.getLocation().getNearbyPlayers(radius)) {
            player.sendMessage(line);
        }
    }
}
