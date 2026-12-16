package uk.co.xfour.worldcraft.modules;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import uk.co.xfour.worldcraft.WorldcraftPlugin;
import uk.co.xfour.worldcraft.flags.CountryInfo;
import uk.co.xfour.worldcraft.flags.CountryLoadResult;
import uk.co.xfour.worldcraft.flags.CountryRegistry;
import uk.co.xfour.worldcraft.flags.FlagMapRenderer;
import uk.co.xfour.worldcraft.flags.FlagMapStore;
import uk.co.xfour.worldcraft.flags.FlagPoleBuilder;
import uk.co.xfour.worldcraft.flags.FlagTextureService;

import java.awt.image.BufferedImage;
import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Module that registers commands for country flags and flag poles.
 */
public class CountriesModule implements Module, CommandExecutor, TabCompleter {
    /**
     * Permission required to place flag poles.
     */
    public static final String FLAGPOLE_PERMISSION = "worldcraft.flagpole";

    /**
     * Permission required to reload the configuration.
     */
    public static final String RELOAD_PERMISSION = "worldcraft.reload";

    private static final String CONFIG_PREFIX = "modules.countries.";
    private static final long MAX_CACHE_TTL_HOURS = 24L * 365 * 10;
    private static final String USAGE = "Usage: /worldcraft <flag|flagpole|reload> <country>";

    private final WorldcraftPlugin plugin;
    private final FlagMapStore flagMapStore;
    private final Set<UUID> pendingRequests = new HashSet<>();
    private volatile CountryRegistry countryRegistry;
    private volatile FlagTextureService flagTextureService;
    private FlagPoleBuilder flagPoleBuilder;
    private volatile boolean ready;

    /**
     * Creates the countries module for Worldcraft.
     *
     * @param plugin plugin instance
     */
    public CountriesModule(WorldcraftPlugin plugin) {
        this.plugin = plugin;
        this.flagMapStore = new FlagMapStore(new File(plugin.getDataFolder(), "flag-maps.yml"), plugin.getLogger());
        reloadServices();
    }

    @Override
    public void start() {
        flagMapStore.load();
        reloadCountriesAsync();
        restoreFlagMapsAsync();
    }

    @Override
    public void stop() {
        ready = false;
        pendingRequests.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Component.text(USAGE, NamedTextColor.YELLOW));
            return true;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (action.equals("reload")) {
            if (!sender.hasPermission(RELOAD_PERMISSION)) {
                sender.sendMessage(Component.text("You do not have permission to reload Worldcraft.",
                        NamedTextColor.RED));
                return true;
            }
            plugin.reloadConfig();
            reloadServices();
            reloadCountriesAsync();
            sender.sendMessage(Component.text("Worldcraft configuration reloaded.", NamedTextColor.GREEN));
            return true;
        }
        boolean flagPole = action.equals("flagpole");
        if (!flagPole && !action.equals("flag")) {
            sender.sendMessage(Component.text(USAGE, NamedTextColor.YELLOW));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
            return true;
        }
        if (flagPole && !player.hasPermission(FLAGPOLE_PERMISSION)) {
            sender.sendMessage(Component.text("You do not have permission to place flag poles.",
                    NamedTextColor.RED));
            return true;
        }
        if (!ready) {
            sender.sendMessage(Component.text("The country list is not available yet. Please try again shortly.",
                    NamedTextColor.YELLOW));
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(Component.text("Please specify a country.", NamedTextColor.YELLOW));
            return true;
        }
        String query = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        Optional<CountryInfo> country = countryRegistry.findCountry(query);
        if (country.isEmpty()) {
            sender.sendMessage(Component.text("Unknown country: " + query, NamedTextColor.RED));
            return true;
        }
        if (flagPole) {
            withFlagImage(player, country.get(), this::placeFlagPole);
        } else {
            withFlagImage(player, country.get(), this::giveFlag);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            options.add("flag");
            if (sender.hasPermission(FLAGPOLE_PERMISSION)) {
                options.add("flagpole");
            }
            if (sender.hasPermission(RELOAD_PERMISSION)) {
                options.add("reload");
            }
            options.removeIf(option -> !option.startsWith(args[0].toLowerCase(Locale.ROOT)));
            return options;
        }
        if (args.length >= 2 && (args[0].equalsIgnoreCase("flag") || args[0].equalsIgnoreCase("flagpole"))) {
            return CountryRegistry.completeCountryName(countryRegistry.getCountryNames(),
                    Arrays.copyOfRange(args, 1, args.length), 20);
        }
        return List.of();
    }

    private void reloadServices() {
        long ttlHours = plugin.getConfig().getLong(CONFIG_PREFIX + "cache-ttl-hours", 168);
        Duration cacheTtl = Duration.ofHours(Math.max(0, Math.min(MAX_CACHE_TTL_HOURS, ttlHours)));
        String countriesUrl = plugin.getConfig().getString(CONFIG_PREFIX + "countries-source-url",
                "https://flagcdn.com/en/codes.json");
        CountryRegistry previous = this.countryRegistry;
        CountryRegistry registry = new CountryRegistry(plugin, countriesUrl, cacheTtl);
        if (previous != null) {
            // Keep serving the known countries until the reloaded list has been read.
            registry.copyCountriesFrom(previous);
        }
        this.countryRegistry = registry;
        String template = plugin.getConfig().getString(CONFIG_PREFIX + "flag-texture-url-template",
                "https://flagcdn.com/w320/{code}.png");
        FlagTextureService.TextureMode mode =
                parseTextureMode(plugin.getConfig().getString(CONFIG_PREFIX + "texture-mode", "hybrid"));
        this.flagTextureService = new FlagTextureService(plugin, template, cacheTtl, mode);
        Material poleMaterial = readBlockMaterial("pole-material", Material.OAK_FENCE, false);
        Material mountMaterial = readBlockMaterial("pole-mount-material", Material.SMOOTH_STONE, true);
        int poleHeight = plugin.getConfig().getInt(CONFIG_PREFIX + "pole-height", 3);
        if (poleHeight != FlagPoleBuilder.clampPoleHeight(poleHeight)) {
            plugin.getLogger().warning("Worldcraft pole-height " + poleHeight + " is outside "
                    + FlagPoleBuilder.MIN_POLE_HEIGHT + "-" + FlagPoleBuilder.MAX_POLE_HEIGHT
                    + " and has been clamped.");
        }
        this.flagPoleBuilder = new FlagPoleBuilder(poleMaterial, mountMaterial, poleHeight);
    }

    private Material readBlockMaterial(String key, Material fallback, boolean requireSolid) {
        String name = plugin.getConfig().getString(CONFIG_PREFIX + key, fallback.name());
        Material material = name == null ? null : Material.matchMaterial(name.trim());
        if (material == null || !material.isBlock() || material.isAir() || (requireSolid && !material.isSolid())) {
            plugin.getLogger().warning("Worldcraft " + key + " '" + name + "' is not a usable"
                    + (requireSolid ? " solid" : "") + " block; using " + fallback + ".");
            return fallback;
        }
        return material;
    }

    private FlagTextureService.TextureMode parseTextureMode(String modeValue) {
        if (modeValue == null) {
            return FlagTextureService.TextureMode.HYBRID;
        }
        try {
            return FlagTextureService.TextureMode.valueOf(modeValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Worldcraft texture-mode '" + modeValue + "' is unknown; using hybrid.");
            return FlagTextureService.TextureMode.HYBRID;
        }
    }

    private void reloadCountriesAsync() {
        CountryRegistry registry = countryRegistry;
        ready = !registry.getCountryNames().isEmpty();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            CountryLoadResult result = registry.loadCountries();
            if (!result.success()) {
                plugin.getLogger().warning(result.message());
            } else {
                plugin.getLogger().info(result.message());
            }
            if (registry == countryRegistry) {
                ready = !registry.getCountryNames().isEmpty();
            }
        });
    }

    /**
     * Gives the flag maps created before the last restart their renderers back; the server does not save them.
     */
    private void restoreFlagMapsAsync() {
        Map<String, Integer> mapIds = flagMapStore.getMapIds();
        if (mapIds.isEmpty()) {
            return;
        }
        FlagTextureService service = flagTextureService;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<Integer, BufferedImage> images = new HashMap<>();
            mapIds.forEach((code, mapId) -> images.put(mapId, service.loadFlagImage(code)));
            runSync(() -> images.forEach((mapId, image) -> {
                MapView mapView = Bukkit.getMap(mapId);
                if (mapView != null) {
                    applyFlagRenderer(mapView, image);
                }
            }));
        });
    }

    /**
     * Loads a flag image off the server thread and then hands it to the action on the server thread.
     * Each player can only have one request in flight.
     */
    private void withFlagImage(Player player, CountryInfo country, BiConsumer<Player, FlagRequest> action) {
        UUID playerId = player.getUniqueId();
        if (!pendingRequests.add(playerId)) {
            player.sendMessage(Component.text("Your previous flag is still being prepared.", NamedTextColor.YELLOW));
            return;
        }
        FlagTextureService service = flagTextureService;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            BufferedImage loaded = null;
            try {
                loaded = service.loadFlagImage(country.code());
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Worldcraft failed to load flag for " + country.code() + ": " + ex);
            }
            BufferedImage image = loaded;
            runSync(() -> {
                pendingRequests.remove(playerId);
                if (!player.isOnline()) {
                    return;
                }
                if (image == null) {
                    player.sendMessage(Component.text("Failed to load flag.", NamedTextColor.RED));
                    return;
                }
                action.accept(player, new FlagRequest(country, image));
            });
        });
    }

    private void runSync(Runnable task) {
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    private void giveFlag(Player player, FlagRequest request) {
        ItemStack mapItem = createFlagMapItem(player.getWorld(), request);
        for (ItemStack leftover : player.getInventory().addItem(mapItem).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        player.sendMessage(Component.text("Delivered flag for " + request.country().name() + ".",
                NamedTextColor.GREEN));
    }

    private void placeFlagPole(Player player, FlagRequest request) {
        ItemStack mapItem = createFlagMapItem(player.getWorld(), request);
        String name = request.country().name();
        switch (flagPoleBuilder.placeFlagPole(player, mapItem)) {
            case PLACED -> player.sendMessage(
                    Component.text("Placed a flag pole for " + name + ".", NamedTextColor.GREEN));
            case NO_SPACE -> player.sendMessage(
                    Component.text("Not enough space to place the flag pole.", NamedTextColor.RED));
            case DENIED -> player.sendMessage(
                    Component.text("You are not allowed to build a flag pole here.", NamedTextColor.RED));
            default -> { }
        }
    }

    private ItemStack createFlagMapItem(World world, FlagRequest request) {
        String code = request.country().code();
        Integer mapId = flagMapStore.getMapId(code);
        MapView mapView = mapId == null ? null : Bukkit.getMap(mapId);
        if (mapView == null) {
            // One shared map per country: repeated requests never consume additional map ids.
            mapView = Bukkit.createMap(world);
            flagMapStore.setMapId(code, mapView.getId());
        }
        applyFlagRenderer(mapView, request.image());
        ItemStack mapItem = new ItemStack(Material.FILLED_MAP);
        MapMeta meta = (MapMeta) mapItem.getItemMeta();
        meta.setMapView(mapView);
        meta.displayName(Component.text(request.country().name() + " Flag", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Generated by Worldcraft", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("No bundled PNGs required", NamedTextColor.DARK_GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        mapItem.setItemMeta(meta);
        return mapItem;
    }

    private void applyFlagRenderer(MapView mapView, BufferedImage image) {
        mapView.setTrackingPosition(false);
        mapView.setUnlimitedTracking(false);
        mapView.setLocked(true);
        // getRenderers() returns a copy, so each renderer has to be removed explicitly.
        for (MapRenderer renderer : mapView.getRenderers()) {
            mapView.removeRenderer(renderer);
        }
        mapView.addRenderer(new FlagMapRenderer(image));
    }

    private record FlagRequest(CountryInfo country, BufferedImage image) {
    }
}
