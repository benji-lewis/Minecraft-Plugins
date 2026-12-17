package uk.greenparty.util;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Small inventory helpers shared by the reward code paths.
 */
public final class Inventories {

    private Inventories() {
    }

    /**
     * Adds an item to a player's inventory and drops whatever does not fit at the player's
     * feet, so rewards are never silently lost when the inventory is full.
     *
     * @param player the player receiving the item
     * @param item   the item stack to hand over
     */
    public static void giveOrDrop(Player player, ItemStack item) {
        for (ItemStack leftover : player.getInventory().addItem(item).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }
}
