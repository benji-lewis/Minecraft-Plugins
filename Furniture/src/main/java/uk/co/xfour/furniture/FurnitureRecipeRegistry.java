package uk.co.xfour.furniture;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Registers crafting recipes for furniture items.
 */
public final class FurnitureRecipeRegistry {
    private final JavaPlugin plugin;
    private final FurnitureItemFactory itemFactory;
    private final List<NamespacedKey> registeredKeys = new ArrayList<>();

    /**
     * Creates a new recipe registry.
     *
     * @param plugin the owning plugin
     * @param itemFactory the item factory
     */
    public FurnitureRecipeRegistry(JavaPlugin plugin, FurnitureItemFactory itemFactory) {
        this.plugin = plugin;
        this.itemFactory = itemFactory;
    }

    /**
     * Registers furniture crafting recipes, replacing any recipes registered by an earlier call.
     *
     * <p>Items that belong to a disabled module do not receive a recipe.</p>
     *
     * @param definitions the furniture definitions
     */
    public void registerRecipes(List<FurnitureItemDefinition> definitions) {
        unregisterRecipes();
        for (FurnitureItemDefinition definition : definitions) {
            if (!itemFactory.isModuleEnabled(definition.module().getKey())) {
                continue;
            }
            try {
                registerRecipe(definition);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Could not register a recipe for furniture item " + definition.key()
                        + ": " + ex.getMessage());
            }
        }
    }

    /**
     * Removes every recipe previously registered by this registry.
     */
    public void unregisterRecipes() {
        for (NamespacedKey key : registeredKeys) {
            Bukkit.removeRecipe(key);
        }
        registeredKeys.clear();
    }

    private void registerRecipe(FurnitureItemDefinition definition) {
        FurnitureModuleType module = definition.module();
        NamespacedKey key = new NamespacedKey(plugin,
                "furniture-" + module.getKey() + "-" + definition.key());
        ShapedRecipe recipe = new ShapedRecipe(key, itemFactory.createItem(definition));
        recipe.shape(module.getRecipeShape());
        for (Map.Entry<Character, org.bukkit.Material> entry : module.getIngredients().entrySet()) {
            recipe.setIngredient(entry.getKey(), entry.getValue());
        }
        Bukkit.removeRecipe(key);
        if (Bukkit.addRecipe(recipe)) {
            registeredKeys.add(key);
        }
    }
}
