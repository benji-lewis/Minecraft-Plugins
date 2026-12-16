package uk.co.xfour.creeperconsent;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

/**
 * Intercepts creeper explosions and runs the consent prompt flow.
 */
public final class ConsentListener implements Listener {
    /** Permission a player needs for creepers to ask them first. */
    public static final String PROMPT_PERMISSION = "creeperconsent.prompt";

    private static final int WAITING_FUSE_TICKS = 1;
    private static final double MAX_ATTACKER_DISTANCE_SQUARED = 32.0 * 32.0;

    private final CreeperConsent plugin;
    private final ConsentTracker tracker;
    private final NamespacedKey frozenKey;

    /**
     * Creates the listener.
     *
     * @param plugin the owning plugin
     * @param tracker the shared consent state
     */
    public ConsentListener(CreeperConsent plugin, ConsentTracker tracker) {
        this.plugin = plugin;
        this.tracker = tracker;
        this.frozenKey = new NamespacedKey(plugin, "frozen");
    }

    /**
     * Remembers which player last attacked a creeper so they can be asked if it never targets anyone.
     *
     * @param event the damage event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreeperDamaged(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Creeper creeper)) {
            return;
        }
        Player attacker = resolvePlayer(event.getDamager());
        if (attacker != null) {
            tracker.recordAttacker(creeper.getUniqueId(), attacker.getUniqueId());
        }
    }

    /**
     * Holds back a creeper explosion until the responsible player has answered.
     *
     * @param event the explosion prime event
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplosionPrime(ExplosionPrimeEvent event) {
        if (!(event.getEntity() instanceof Creeper creeper)) {
            return;
        }
        UUID creeperId = creeper.getUniqueId();
        if (tracker.consumeApproval(creeperId)) {
            return;
        }
        if (tracker.isPending(creeperId)) {
            event.setCancelled(true);
            return;
        }
        Player player = findResponsiblePlayer(creeper);
        if (player == null) {
            return;
        }
        event.setCancelled(true);
        tracker.setPending(creeperId, player.getUniqueId());
        freeze(creeper);
        if (!hasPromptOpen(player)) {
            openPrompt(player, creeperId);
        }
    }

    /**
     * Handles clicks on the prompt buttons.
     *
     * @param event the click event
     */
    @EventHandler
    public void onPromptClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ConsentPrompt prompt)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        PromptAction action = PromptAction.fromSlot(event.getRawSlot());
        if (action == PromptAction.NONE) {
            return;
        }
        resolve(player, prompt.creeperId(), action);
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
            openNextPrompt(player);
        });
    }

    /**
     * Stops items being dragged into the prompt.
     *
     * @param event the drag event
     */
    @EventHandler
    public void onPromptDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ConsentPrompt) {
            event.setCancelled(true);
        }
    }

    /**
     * Reopens the prompt when a player right-clicks a creeper that is waiting on them.
     *
     * @param event the interaction event
     */
    @EventHandler(ignoreCancelled = true)
    public void onCreeperInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof Creeper creeper)) {
            return;
        }
        UUID playerId = event.getPlayer().getUniqueId();
        if (tracker.pendingPlayer(creeper.getUniqueId()).filter(playerId::equals).isPresent()) {
            event.setCancelled(true);
            openPrompt(event.getPlayer(), creeper.getUniqueId());
        }
    }

    /**
     * Releases creepers that were waiting on a player who has left.
     *
     * @param event the quit event
     */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        for (UUID creeperId : tracker.forgetPlayer(event.getPlayer().getUniqueId())) {
            if (Bukkit.getEntity(creeperId) instanceof Creeper creeper) {
                unfreeze(creeper);
            }
        }
    }

    /**
     * Forgets creepers that die, despawn or are unloaded.
     *
     * @param event the removal event
     */
    @EventHandler
    public void onCreeperRemoved(EntityRemoveFromWorldEvent event) {
        if (!(event.getEntity() instanceof Creeper creeper)) {
            return;
        }
        UUID creeperId = creeper.getUniqueId();
        UUID playerId = tracker.pendingPlayer(creeperId).orElse(null);
        tracker.forget(creeperId);
        if (playerId == null || !plugin.isEnabled()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && isPromptFor(player, creeperId)) {
                player.closeInventory();
                openNextPrompt(player);
            }
        });
    }

    /**
     * Thaws creepers that were left frozen by an unclean shutdown or a chunk unload.
     *
     * @param event the entity load event
     */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Creeper creeper && !tracker.isPending(creeper.getUniqueId())) {
                unfreeze(creeper);
            }
        }
    }

    /**
     * Keeps waiting creepers from re-priming and drops any that no longer exist.
     */
    public void tickWaitingCreepers() {
        for (UUID creeperId : tracker.pendingCreepers()) {
            if (!(Bukkit.getEntity(creeperId) instanceof Creeper creeper) || !creeper.isValid()) {
                tracker.forget(creeperId);
                continue;
            }
            if (creeper.getFuseTicks() > WAITING_FUSE_TICKS) {
                creeper.setFuseTicks(WAITING_FUSE_TICKS);
            }
        }
    }

    /**
     * Thaws every frozen creeper in the loaded worlds, for use on startup.
     */
    public void thawLoadedCreepers() {
        for (World world : Bukkit.getWorlds()) {
            for (Creeper creeper : world.getEntitiesByClass(Creeper.class)) {
                if (!tracker.isPending(creeper.getUniqueId())) {
                    unfreeze(creeper);
                }
            }
        }
    }

    /**
     * Releases every waiting creeper and closes open prompts, for use on shutdown.
     */
    public void releaseAll() {
        for (UUID creeperId : tracker.pendingCreepers()) {
            if (Bukkit.getEntity(creeperId) instanceof Creeper creeper) {
                unfreeze(creeper);
            }
        }
        tracker.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (hasPromptOpen(player)) {
                player.closeInventory();
            }
        }
    }

    private void resolve(Player player, UUID creeperId, PromptAction action) {
        boolean askedThisPlayer = tracker.pendingPlayer(creeperId).filter(player.getUniqueId()::equals).isPresent();
        if (!askedThisPlayer) {
            return;
        }
        if (!(Bukkit.getEntity(creeperId) instanceof Creeper creeper) || !creeper.isValid()) {
            tracker.forget(creeperId);
            return;
        }
        if (action == PromptAction.ACCEPT) {
            tracker.approve(creeperId);
            unfreeze(creeper);
            creeper.explode();
            // Another plugin may have vetoed the explosion; do not leave a stale approval behind.
            tracker.consumeApproval(creeperId);
        } else {
            tracker.forget(creeperId);
            World world = creeper.getWorld();
            world.spawnParticle(Particle.POOF, creeper.getLocation().add(0.0, 0.8, 0.0), 12, 0.25, 0.5, 0.25, 0.02);
            world.playSound(creeper.getLocation(), Sound.ENTITY_CREEPER_HURT, 0.8f, 1.4f);
            creeper.remove();
        }
    }

    private void openNextPrompt(Player player) {
        if (!player.isOnline()) {
            return;
        }
        List<UUID> waiting = tracker.pendingFor(player.getUniqueId());
        if (!waiting.isEmpty() && !hasPromptOpen(player)) {
            openPrompt(player, waiting.get(0));
        }
    }

    private void openPrompt(Player player, UUID creeperId) {
        ConsentPrompt prompt = new ConsentPrompt(creeperId, plugin.titleMessage(), plugin.acceptMessage(),
            plugin.denyMessage());
        player.openInventory(prompt.getInventory());
    }

    private Player findResponsiblePlayer(Creeper creeper) {
        if (creeper.getTarget() instanceof Player target && canBeAsked(target)) {
            return target;
        }
        UUID attackerId = tracker.lastAttacker(creeper.getUniqueId()).orElse(null);
        Player attacker = attackerId == null ? null : Bukkit.getPlayer(attackerId);
        if (attacker != null && canBeAsked(attacker) && attacker.getWorld().equals(creeper.getWorld())
            && attacker.getLocation().distanceSquared(creeper.getLocation()) <= MAX_ATTACKER_DISTANCE_SQUARED) {
            return attacker;
        }
        return null;
    }

    private boolean canBeAsked(Player player) {
        return player.isOnline() && !player.isDead() && player.hasPermission(PROMPT_PERMISSION);
    }

    private void freeze(Creeper creeper) {
        if (!plugin.freezeWhileWaiting() || !creeper.hasAI()) {
            return;
        }
        creeper.setAI(false);
        creeper.getPersistentDataContainer().set(frozenKey, PersistentDataType.BYTE, (byte) 1);
    }

    private void unfreeze(Creeper creeper) {
        if (creeper.getPersistentDataContainer().has(frozenKey, PersistentDataType.BYTE)) {
            creeper.getPersistentDataContainer().remove(frozenKey);
            creeper.setAI(true);
        }
    }

    private static boolean hasPromptOpen(Player player) {
        return player.getOpenInventory().getTopInventory().getHolder() instanceof ConsentPrompt;
    }

    private static boolean isPromptFor(Player player, UUID creeperId) {
        return player.getOpenInventory().getTopInventory().getHolder() instanceof ConsentPrompt prompt
            && prompt.creeperId().equals(creeperId);
    }

    private static Player resolvePlayer(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }
}
