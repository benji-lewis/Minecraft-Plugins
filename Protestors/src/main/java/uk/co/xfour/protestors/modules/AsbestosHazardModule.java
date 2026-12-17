package uk.co.xfour.protestors.modules;

import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import uk.co.xfour.protestors.util.Chance;

/**
 * Drops asbestos from deep rock and poisons players who carry it.
 */
public class AsbestosHazardModule implements Module, Listener {
    private static final String CONFIG = "modules.asbestos-hazard.";
    private static final int MAX_AMPLIFIER = 3;
    private static final int ITEMS_PER_AMPLIFIER = 4;
    private static final Set<Material> HOST_ROCK = EnumSet.of(
        Material.STONE, Material.COBBLESTONE, Material.DEEPSLATE, Material.COBBLED_DEEPSLATE,
        Material.GRANITE, Material.DIORITE, Material.ANDESITE, Material.TUFF, Material.CALCITE,
        Material.BLACKSTONE, Material.BASALT, Material.SMOOTH_BASALT);

    private final JavaPlugin plugin;
    private final Random random = new Random();
    private NamespacedKey asbestosKey;
    private BukkitTask task;

    /**
     * Creates the module.
     *
     * @param plugin the owning plugin
     */
    public AsbestosHazardModule(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void start() {
        asbestosKey = new NamespacedKey(plugin, "asbestos_item");
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::applyEffects, 40L, 40L);
    }

    @Override
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /**
     * Converts the amount of asbestos a player carries into a poison amplifier.
     *
     * @param asbestosCount the number of asbestos items carried
     * @return the amplifier to apply, or {@code -1} when the player carries none
     */
    public static int poisonAmplifier(int asbestosCount) {
        if (asbestosCount <= 0) {
            return -1;
        }
        return Math.min(MAX_AMPLIFIER, asbestosCount / ITEMS_PER_AMPLIFIER);
    }

    /**
     * Possibly drops asbestos when a survival player mines deep rock.
     *
     * @param event the block break event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (event.getPlayer().getGameMode() != GameMode.SURVIVAL || !event.isDropItems()) {
            return;
        }
        if (!HOST_ROCK.contains(event.getBlock().getType())) {
            return;
        }
        if (event.getBlock().getY() > plugin.getConfig().getInt(CONFIG + "max-y", 32)) {
            return;
        }
        if (!Chance.roll(random, plugin.getConfig().getDouble(CONFIG + "drop-chance", 0.12))) {
            return;
        }
        event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5),
            createAsbestos());
    }

    private ItemStack createAsbestos() {
        ItemStack item = new ItemStack(Material.GRAY_DYE);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Asbestos", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("Hazardous material", NamedTextColor.DARK_RED)
                .decoration(TextDecoration.ITALIC, false)));
            meta.getPersistentDataContainer().set(asbestosKey, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    private void applyEffects() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            int count = 0;
            for (ItemStack item : player.getInventory().getContents()) {
                if (item == null || item.getType() != Material.GRAY_DYE || !item.hasItemMeta()) {
                    continue;
                }
                if (item.getItemMeta().getPersistentDataContainer().has(asbestosKey, PersistentDataType.BYTE)) {
                    count += item.getAmount();
                }
            }
            int amplifier = poisonAmplifier(count);
            if (amplifier >= 0) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 120, amplifier, true, true));
            }
        }
    }
}
