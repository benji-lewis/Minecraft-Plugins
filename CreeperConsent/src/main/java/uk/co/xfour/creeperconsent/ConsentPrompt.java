package uk.co.xfour.creeperconsent;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * The consent prompt shown to a player on behalf of one creeper.
 *
 * <p>The prompt is its own {@link InventoryHolder}, which lets listeners recognise it reliably
 * instead of guessing from the inventory size or title.</p>
 */
public final class ConsentPrompt implements InventoryHolder {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final UUID creeperId;
    private final Inventory inventory;

    /**
     * Creates a prompt for a creeper.
     *
     * @param creeperId the creeper asking for permission
     * @param title the prompt title, with optional {@code &} colour codes
     * @param acceptLabel the accept button label, with optional {@code &} colour codes
     * @param denyLabel the deny button label, with optional {@code &} colour codes
     */
    public ConsentPrompt(UUID creeperId, String title, String acceptLabel, String denyLabel) {
        this.creeperId = creeperId;
        this.inventory = Bukkit.createInventory(this, PromptAction.PROMPT_SIZE, LEGACY.deserialize(title));

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, Component.space());
        for (int slot = 0; slot < PromptAction.PROMPT_SIZE; slot++) {
            inventory.setItem(slot, filler);
        }
        inventory.setItem(PromptAction.ACCEPT.slot(),
            button(Material.LIME_WOOL, label(acceptLabel, NamedTextColor.GREEN)));
        inventory.setItem(PromptAction.DENY.slot(),
            button(Material.RED_WOOL, label(denyLabel, NamedTextColor.RED)));
    }

    /**
     * Returns the creeper this prompt belongs to.
     *
     * @return the creeper's unique id
     */
    public UUID creeperId() {
        return creeperId;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    private static Component label(String text, NamedTextColor defaultColor) {
        return LEGACY.deserialize(text).colorIfAbsent(defaultColor);
    }

    private static ItemStack button(Material material, Component name) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(name.decoration(TextDecoration.ITALIC, false)));
        return item;
    }
}
