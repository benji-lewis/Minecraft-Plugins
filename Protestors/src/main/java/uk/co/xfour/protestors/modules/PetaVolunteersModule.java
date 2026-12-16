package uk.co.xfour.protestors.modules;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import uk.co.xfour.protestors.util.Chance;
import uk.co.xfour.protestors.util.Vectors;

/**
 * Spawns PETA volunteers that scold players who kill animals.
 */
public class PetaVolunteersModule implements Module, Listener {
    private static final String CONFIG = "modules.peta-volunteers.";
    private static final Component SCOLDING = Component.text("[PETA]", NamedTextColor.RED)
        .append(Component.text(" Stop harming animals!", NamedTextColor.YELLOW));

    private final JavaPlugin plugin;
    private final Random random = new Random();
    private final Set<UUID> volunteers = new HashSet<>();
    private NamespacedKey volunteerKey;

    /**
     * Creates the module.
     *
     * @param plugin the owning plugin
     */
    public PetaVolunteersModule(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void start() {
        volunteerKey = new NamespacedKey(plugin, "peta_volunteer");
    }

    @Override
    public void stop() {
        for (UUID id : volunteers) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                entity.remove();
            }
        }
        volunteers.clear();
    }

    /**
     * Possibly spawns a volunteer where a player has killed an animal.
     *
     * @param event the death event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnimalDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Animals) || event.getEntity().getKiller() == null) {
            return;
        }
        if (!Chance.roll(random, plugin.getConfig().getDouble(CONFIG + "spawn-chance", 0.3))) {
            return;
        }
        Location location = event.getEntity().getLocation().add(Vectors.randomHorizontalOffset(random, 0.5, 2.0));
        Villager villager = location.getWorld().spawn(location, Villager.class, spawned -> {
            spawned.customName(Component.text("PETA Volunteer", NamedTextColor.LIGHT_PURPLE));
            spawned.setCustomNameVisible(true);
            spawned.setAdult();
            // Not saved to disk, so volunteers cannot outlive their despawn timers across a restart.
            spawned.setPersistent(false);
            spawned.getPersistentDataContainer().set(volunteerKey, PersistentDataType.BYTE, (byte) 1);
        });
        UUID id = villager.getUniqueId();
        volunteers.add(id);
        scold(villager);
        long despawnTicks = Math.max(1L, plugin.getConfig().getLong(CONFIG + "despawn-ticks", 600L));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            volunteers.remove(id);
            if (villager.isValid()) {
                villager.remove();
            }
        }, despawnTicks);
    }

    /**
     * Replaces trading with a telling-off when a player right-clicks a volunteer.
     *
     * @param event the interaction event
     */
    @EventHandler(ignoreCancelled = true)
    public void onVolunteerTrade(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager villager)
            || !villager.getPersistentDataContainer().has(volunteerKey, PersistentDataType.BYTE)) {
            return;
        }
        event.setCancelled(true);
        // The event fires once per hand; only scold for the main hand.
        if (event.getHand() == EquipmentSlot.HAND) {
            scold(villager);
        }
    }

    private void scold(Villager villager) {
        double radius = plugin.getConfig().getDouble(CONFIG + "radius", 14.0);
        for (Player player : villager.getLocation().getNearbyPlayers(radius)) {
            player.sendMessage(SCOLDING);
        }
    }
}
