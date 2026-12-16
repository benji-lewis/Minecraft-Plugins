package uk.co.xfour.protestors.modules;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import uk.co.xfour.protestors.util.Cooldowns;

/**
 * Lightweight Kim Jong Un inspired module: sneak and right-click with a fire charge to launch a strike.
 */
public class KimJongUnModule implements Module, Listener {
    /** Permission needed to launch a strike. */
    public static final String LAUNCH_PERMISSION = "protestors.kimjongun.launch";

    private static final String CONFIG = "modules.kim-jong-un.";
    private static final float MAX_POWER = 16.0f;

    private final JavaPlugin plugin;
    private final Cooldowns cooldowns = new Cooldowns();

    /**
     * Creates the module.
     *
     * @param plugin the owning plugin
     */
    public KimJongUnModule(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void start() {
        plugin.getLogger().info("Kim Jong Un module enabled.");
    }

    @Override
    public void stop() {
        cooldowns.clearAll();
    }

    /**
     * Launches a strike at the block a sneaking player is looking at.
     *
     * @param event the interaction event
     */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        // The event also fires for the off hand, left clicks and pressure plates; only react once.
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!player.isSneaking() || held.getType() != Material.FIRE_CHARGE) {
            return;
        }
        if (!plugin.getConfig().getBoolean(CONFIG + "fire-charge-launch-enabled", true)
            || !player.hasPermission(LAUNCH_PERMISSION)) {
            return;
        }
        // From here on the fire charge is a launcher, so never let it start a fire as well.
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);

        int range = Math.max(1, Math.min(120, plugin.getConfig().getInt(CONFIG + "range", 80)));
        Block target = player.getTargetBlockExact(range);
        if (target == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long cooldownMillis = Math.round(plugin.getConfig().getDouble(CONFIG + "cooldown-seconds", 5.0) * 1000.0);
        if (!cooldowns.tryUse(player.getUniqueId(), now, cooldownMillis)) {
            long seconds = (cooldowns.remainingMillis(player.getUniqueId(), now) + 999L) / 1000L;
            player.sendActionBar(Component.text("Reloading... " + seconds + "s", NamedTextColor.GRAY));
            return;
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            held.subtract();
        }
        float power = (float) Math.max(0.0, Math.min(MAX_POWER, plugin.getConfig().getDouble(CONFIG + "power", 3.5)));
        // Naming the player as the source lets protection plugins attribute and veto the explosion.
        target.getWorld().createExplosion(target.getLocation().toCenterLocation(), power, false, true, player);
        player.sendMessage(Component.text("[KimJongUn] Payload delivered.", NamedTextColor.RED));
    }

    /**
     * Forgets a player's cooldown when they leave.
     *
     * @param event the quit event
     */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cooldowns.clear(event.getPlayer().getUniqueId());
    }
}
