package uk.co.xfour.furniture;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Builds custom furniture items from configuration.
 */
public final class FurnitureItemFactory {
    private static final String DATA_KEY = "furniture-item";
    private static final String DEFAULT_ITEM_SECTION = "items";

    private static final Map<String, Material> DEFAULT_MATERIALS = Map.ofEntries(
            Map.entry("oak-armchair", Material.OAK_STAIRS),
            Map.entry("spruce-sofa", Material.SPRUCE_STAIRS),
            Map.entry("crimson-bench", Material.CRIMSON_STAIRS),
            Map.entry("leather-recliner", Material.BROWN_WOOL),
            Map.entry("oak-dining-table", Material.OAK_SLAB),
            Map.entry("birch-coffee-table", Material.BIRCH_SLAB),
            Map.entry("granite-side-table", Material.POLISHED_GRANITE_SLAB),
            Map.entry("glass-console-table", Material.GLASS),
            Map.entry("wardrobe", Material.BARREL),
            Map.entry("cabinet", Material.CHEST),
            Map.entry("dresser", Material.BROWN_SHULKER_BOX),
            Map.entry("bookshelf", Material.BOOKSHELF),
            Map.entry("chandelier", Material.SOUL_LANTERN),
            Map.entry("floor-lamp", Material.LANTERN),
            Map.entry("wall-sconce", Material.LANTERN),
            Map.entry("lantern-stand", Material.LANTERN),
            Map.entry("rug", Material.RED_CARPET),
            Map.entry("wall-clock", Material.CLOCK),
            Map.entry("vase", Material.FLOWER_POT),
            Map.entry("painting-set", Material.PAINTING),
            Map.entry("patio-chair", Material.OAK_STAIRS),
            Map.entry("garden-bench", Material.OAK_STAIRS),
            Map.entry("pergola", Material.OAK_FENCE),
            Map.entry("firepit", Material.CAMPFIRE),
            Map.entry("oven-range", Material.BLAST_FURNACE),
            Map.entry("kitchen-island", Material.SMOOTH_QUARTZ),
            Map.entry("pantry-shelf", Material.BARREL),
            Map.entry("sink-unit", Material.CAULDRON),
            Map.entry("canopy-bed", Material.WHITE_WOOL),
            Map.entry("bunk-bed", Material.LIGHT_GRAY_WOOL),
            Map.entry("bedside-table", Material.OAK_SLAB),
            Map.entry("vanity", Material.CARTOGRAPHY_TABLE),
            Map.entry("bathtub", Material.QUARTZ_STAIRS),
            Map.entry("sink-basin", Material.CAULDRON),
            Map.entry("towel-rack", Material.WHITE_BANNER),
            Map.entry("mirror", Material.GLASS_PANE));

    private static final Map<String, FurniturePlacementStyle> DEFAULT_PLACEMENTS = Map.ofEntries(
            Map.entry("wall-clock", FurniturePlacementStyle.WALL_DECOR),
            Map.entry("wall-sconce", FurniturePlacementStyle.WALL_DECOR),
            Map.entry("painting-set", FurniturePlacementStyle.WALL_DECOR),
            Map.entry("towel-rack", FurniturePlacementStyle.WALL_DECOR),
            Map.entry("mirror", FurniturePlacementStyle.WALL_DECOR));

    private final NamespacedKey namespacedKey;
    private final NamespacedKey moduleNamespacedKey;
    private final JavaPlugin plugin;
    private final Map<String, FurnitureItemDefinition> definitions = new LinkedHashMap<>();

    /**
     * Creates a new furniture item factory.
     *
     * @param plugin the owning plugin
     */
    public FurnitureItemFactory(JavaPlugin plugin) {
        this.plugin = plugin;
        this.namespacedKey = new NamespacedKey(plugin, DATA_KEY);
        this.moduleNamespacedKey = new NamespacedKey(plugin, "furniture-module");
    }

    /**
     * (Re)loads all furniture items defined in config and replaces the cached definitions.
     *
     * <p>Items of disabled modules are still loaded so that furniture which is already placed in the world can be
     * recovered; use {@link #isModuleEnabled(String)} to decide whether an item may be crafted or placed. Item keys
     * that are invalid, duplicated or beyond {@code modules.tuning.max-items-per-module} are skipped.</p>
     *
     * @return the item definitions
     */
    public List<FurnitureItemDefinition> loadDefinitions() {
        this.definitions.clear();
        ConfigurationSection modules = plugin.getConfig().getConfigurationSection("modules");
        if (modules == null) {
            return List.of();
        }
        int limit = FurnitureRegistry.normaliseLimit(
                plugin.getConfig().getInt("modules.tuning.max-items-per-module", 24));
        for (String moduleKey : modules.getKeys(false)) {
            if ("tuning".equals(moduleKey)) {
                continue;
            }
            FurnitureModuleType moduleType = FurnitureModuleType.fromKey(moduleKey);
            if (moduleType == null) {
                plugin.getLogger().warning("Ignoring unknown furniture module '" + moduleKey + "'.");
                continue;
            }
            List<String> items = FurnitureRegistry.limitItems(
                    plugin.getConfig().getStringList("modules." + moduleKey + ".items"), limit);
            for (String itemKey : items) {
                if (!FurnitureRegistry.isValidItemKey(itemKey)) {
                    plugin.getLogger().warning("Ignoring furniture item '" + itemKey + "' in module " + moduleKey
                            + ": keys may only contain a-z, 0-9, '.', '_' and '-'.");
                    continue;
                }
                if (this.definitions.containsKey(itemKey)) {
                    plugin.getLogger().warning("Ignoring duplicate furniture item '" + itemKey + "' in module "
                            + moduleKey + ".");
                    continue;
                }
                this.definitions.put(itemKey, buildDefinition(itemKey, moduleType));
            }
        }
        return getDefinitions();
    }

    /**
     * Returns the definitions cached by the last call to {@link #loadDefinitions()}.
     *
     * @return an immutable copy of the loaded item definitions, in configuration order
     */
    public List<FurnitureItemDefinition> getDefinitions() {
        return List.copyOf(definitions.values());
    }

    /**
     * Checks whether a module is enabled in the configuration.
     *
     * @param moduleKey the module config key, for example {@code seating}
     * @return true if the module is enabled
     */
    public boolean isModuleEnabled(String moduleKey) {
        return plugin.getConfig().getBoolean("modules." + moduleKey + ".enabled", true);
    }

    /**
     * Builds a custom furniture item.
     *
     * @param definition the item definition
     * @return the item stack
     */
    public ItemStack createItem(FurnitureItemDefinition definition) {
        ItemStack item = new ItemStack(definition.itemMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.GOLD + definition.displayName());
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            PersistentDataContainer container = meta.getPersistentDataContainer();
            container.set(namespacedKey, PersistentDataType.STRING, definition.key());
            container.set(moduleNamespacedKey, PersistentDataType.STRING, definition.module().getKey());
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * Returns a furniture definition by key.
     *
     * @param key the furniture key
     * @return the definition or null
     */
    public FurnitureItemDefinition getDefinition(String key) {
        if (key == null) {
            return null;
        }
        return definitions.get(key.toLowerCase(Locale.ROOT));
    }

    /**
     * Extracts the furniture item key from a stack.
     *
     * @param item the item stack
     * @return the key or null
     */
    public String getItemKey(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        return meta.getPersistentDataContainer().get(namespacedKey, PersistentDataType.STRING);
    }

    /**
     * Extracts the module key from a stack.
     *
     * @param item the item stack
     * @return the module key or null
     */
    public String getModuleKey(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        return meta.getPersistentDataContainer().get(moduleNamespacedKey, PersistentDataType.STRING);
    }

    private FurnitureItemDefinition buildDefinition(String itemKey, FurnitureModuleType moduleType) {
        String displayName = FurnitureRegistry.toDisplayName(itemKey);
        ConfigurationSection itemSection =
                plugin.getConfig().getConfigurationSection(DEFAULT_ITEM_SECTION + "." + itemKey);
        Material defaultMaterial = DEFAULT_MATERIALS.getOrDefault(itemKey, moduleType.getDisplayMaterial());
        Material itemMaterial = resolveMaterial(itemSection, "item-material", defaultMaterial);
        if (itemMaterial.isAir() || !itemMaterial.isItem()) {
            plugin.getLogger().warning("Material " + itemMaterial + " cannot be held as an item; furniture item "
                    + itemKey + " uses " + defaultMaterial + " instead.");
            itemMaterial = defaultMaterial;
        }
        Material placedMaterial = resolveMaterial(itemSection, "place-material", itemMaterial);
        FurniturePlacementStyle placementStyle = resolvePlacementStyle(itemKey, itemSection);
        if (placementStyle == FurniturePlacementStyle.BLOCK && (placedMaterial.isAir() || !placedMaterial.isBlock())) {
            Material fallback = itemMaterial.isBlock() ? itemMaterial : moduleType.getDisplayMaterial();
            plugin.getLogger().warning("Material " + placedMaterial + " is not a placeable block; furniture item "
                    + itemKey + " places " + fallback + " instead.");
            placedMaterial = fallback;
        } else if (placementStyle == FurniturePlacementStyle.WALL_DECOR
                && (placedMaterial.isAir() || !placedMaterial.isItem())) {
            plugin.getLogger().warning("Material " + placedMaterial + " cannot be shown as wall decor; furniture item "
                    + itemKey + " shows " + itemMaterial + " instead.");
            placedMaterial = itemMaterial;
        }
        return new FurnitureItemDefinition(itemKey, displayName, itemMaterial, placedMaterial, placementStyle,
                moduleType);
    }

    private FurniturePlacementStyle resolvePlacementStyle(String itemKey, ConfigurationSection section) {
        if (section != null) {
            String placement = section.getString("placement");
            if (placement != null) {
                try {
                    return FurniturePlacementStyle.valueOf(placement.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                    plugin.getLogger().warning("Unknown placement style '" + placement + "' for furniture item "
                            + itemKey + ". Using default placement.");
                }
            }
        }
        return DEFAULT_PLACEMENTS.getOrDefault(itemKey, FurniturePlacementStyle.BLOCK);
    }

    private Material resolveMaterial(ConfigurationSection section, String key, Material fallback) {
        if (section == null) {
            return fallback;
        }
        String materialName = section.getString(key);
        if (materialName == null) {
            return fallback;
        }
        Material material = Material.matchMaterial(materialName.trim());
        if (material == null) {
            plugin.getLogger().warning("Unknown material '" + materialName + "' in furniture item configuration.");
            return fallback;
        }
        return material;
    }
}
