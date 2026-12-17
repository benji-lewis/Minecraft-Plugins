package uk.co.xfour.transport;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import uk.co.xfour.transport.modules.CarsModule;
import uk.co.xfour.transport.modules.Module;
import uk.co.xfour.transport.modules.PlanesModule;
import uk.co.xfour.transport.modules.RailSystemsModule;
import uk.co.xfour.transport.modules.SpaceshipsModule;
import uk.co.xfour.transport.modules.TrainsModule;

/**
 * Main plugin entrypoint for Transport.
 */
public final class TransportPlugin extends JavaPlugin {
    private final List<Module> modules = new ArrayList<>();
    private TransportRecipeRegistry recipeRegistry;
    private TransportListener listener;

    /**
     * Loads configuration, registers recipes, listeners and commands, then starts every module.
     */
    @Override
    public void onEnable() {
        ResourceUpdater.update(this, "config.yml");
        Logger logger = getLogger();

        boolean spaceTravelAvailable = Bukkit.getPluginManager().isPluginEnabled("SpaceTravel");
        TransportItemFactory itemFactory = new TransportItemFactory(this);
        recipeRegistry = new TransportRecipeRegistry(this, itemFactory);
        recipeRegistry.registerRecipes();
        listener = new TransportListener(this, itemFactory);
        getServer().getPluginManager().registerEvents(listener, this);

        modules.add(new TrainsModule(this));
        modules.add(new PlanesModule(this));
        modules.add(new CarsModule(this));
        modules.add(new RailSystemsModule(this));
        modules.add(new SpaceshipsModule(this, spaceTravelAvailable));

        PluginCommand command = getCommand("transport");
        if (command != null) {
            TransportCommand transportCommand = new TransportCommand(this, modules, itemFactory);
            command.setExecutor(transportCommand);
            command.setTabCompleter(transportCommand);
        }

        for (Module module : modules) {
            module.start();
        }
        // Pick up vehicles that were loaded before this plugin was enabled.
        listener.resumeLoadedVehicles();

        logger.info("Transport modules initialised.");
    }

    /**
     * Stops every module, cancels vehicle tasks and removes the recipes registered by this plugin.
     */
    @Override
    public void onDisable() {
        for (Module module : modules) {
            module.stop();
        }
        modules.clear();
        if (listener != null) {
            listener.shutdown();
            listener = null;
        }
        if (recipeRegistry != null) {
            recipeRegistry.unregisterRecipes();
            recipeRegistry = null;
        }
        getLogger().info("Transport modules stopped.");
    }
}
