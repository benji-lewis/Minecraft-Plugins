package uk.co.xfour.furniture;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import uk.co.xfour.furniture.modules.Module;

/**
 * Handles the /furniture command interactions.
 */
public final class FurnitureCommand implements CommandExecutor, TabCompleter {
    /**
     * Permission required for the {@code reload} and {@code give} subcommands.
     */
    public static final String ADMIN_PERMISSION = "furniture.admin";

    private final JavaPlugin plugin;
    private final List<Module> modules;
    private final FurnitureItemFactory itemFactory;
    private final Runnable reloadAction;

    /**
     * Creates a new furniture command handler.
     *
     * @param plugin the owning plugin
     * @param modules the configured modules
     * @param itemFactory the item factory holding the loaded furniture definitions
     * @param reloadAction the action that reloads and re-applies the plugin configuration
     */
    public FurnitureCommand(JavaPlugin plugin, List<Module> modules, FurnitureItemFactory itemFactory,
                            Runnable reloadAction) {
        this.plugin = plugin;
        this.modules = new ArrayList<>(modules);
        this.itemFactory = itemFactory;
        this.reloadAction = reloadAction;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || "status".equalsIgnoreCase(args[0])) {
            sendStatus(sender);
            return true;
        }
        if ("reload".equalsIgnoreCase(args[0])) {
            if (!checkAdmin(sender)) {
                return true;
            }
            reloadAction.run();
            sender.sendMessage("Furniture configuration reloaded.");
            return true;
        }
        if ("give".equalsIgnoreCase(args[0])) {
            if (!checkAdmin(sender)) {
                return true;
            }
            handleGive(sender, label, args);
            return true;
        }
        sender.sendMessage("Usage: /" + label + " <status|reload|give>");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean admin = sender.hasPermission(ADMIN_PERMISSION);
        if (args.length == 1) {
            List<String> subcommands = admin ? List.of("status", "reload", "give") : List.of("status");
            return subcommands.stream()
                    .filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        if (!admin) {
            return List.of();
        }
        if (args.length == 2 && "give".equalsIgnoreCase(args[0])) {
            List<String> options = new ArrayList<>();
            if (sender instanceof Player) {
                options.addAll(getItemKeys());
            }
            options.addAll(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
            return options.stream()
                    .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        if (args.length == 3 && "give".equalsIgnoreCase(args[0])) {
            if (Bukkit.getPlayerExact(args[1]) != null) {
                return getItemKeys().stream()
                        .filter(option -> option.startsWith(args[2].toLowerCase(Locale.ROOT)))
                        .collect(Collectors.toList());
            }
        }
        return List.of();
    }

    private boolean checkAdmin(CommandSender sender) {
        if (sender.hasPermission(ADMIN_PERMISSION)) {
            return true;
        }
        sender.sendMessage("You do not have permission to do that.");
        return false;
    }

    private void sendStatus(CommandSender sender) {
        sender.sendMessage("Furniture modules:");
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("modules");
        if (section == null) {
            sender.sendMessage("- No module configuration found.");
            return;
        }
        for (String key : section.getKeys(false)) {
            if ("tuning".equals(key)) {
                continue;
            }
            sender.sendMessage("- " + key + ": " + (itemFactory.isModuleEnabled(key) ? "enabled" : "disabled"));
        }
        sender.sendMessage("Loaded module count: " + modules.size());
    }

    private void handleGive(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("Usage: /" + label + " give <player> <item> [amount]");
            return;
        }
        Player target = null;
        int itemIndex = 1;
        // A leading item key always means "give to myself", even if the name also matches a player.
        if (args.length >= 3 && itemFactory.getDefinition(args[1]) == null) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage("Player " + args[1] + " is not online.");
                return;
            }
            itemIndex = 2;
        }
        if (target == null) {
            if (sender instanceof Player player) {
                target = player;
            } else {
                sender.sendMessage("You must specify an online player.");
                return;
            }
        }
        FurnitureItemDefinition definition = itemFactory.getDefinition(args[itemIndex]);
        if (definition == null) {
            sender.sendMessage("Unknown furniture item. Available: " + String.join(", ", getItemKeys()));
            return;
        }
        int amount = 1;
        int amountIndex = itemIndex + 1;
        if (args.length > amountIndex) {
            amount = FurnitureRegistry.parseGiveAmount(args[amountIndex]);
            if (amount < 1) {
                sender.sendMessage("Amount must be a whole number between 1 and "
                        + FurnitureRegistry.MAX_GIVE_AMOUNT + ".");
                return;
            }
        }
        ItemStack template = itemFactory.createItem(definition);
        for (int stackSize : FurnitureRegistry.splitIntoStacks(amount, template.getMaxStackSize())) {
            ItemStack stack = template.clone();
            stack.setAmount(stackSize);
            for (ItemStack remaining : target.getInventory().addItem(stack).values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), remaining);
            }
        }
        sender.sendMessage("Gave " + amount + " " + definition.displayName() + " to " + target.getName() + ".");
        if (!sender.equals(target)) {
            target.sendMessage("You received " + amount + " " + definition.displayName() + ".");
        }
    }

    private List<String> getItemKeys() {
        return itemFactory.getDefinitions().stream()
                .map(FurnitureItemDefinition::key)
                .sorted()
                .collect(Collectors.toList());
    }
}
