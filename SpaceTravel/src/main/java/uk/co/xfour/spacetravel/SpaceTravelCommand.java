package uk.co.xfour.spacetravel;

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
import uk.co.xfour.spacetravel.modules.Module;

/**
 * Handles the /spacetravel command interactions.
 */
public final class SpaceTravelCommand implements CommandExecutor, TabCompleter {
    /** Permission required for the reload and give subcommands. */
    public static final String ADMIN_PERMISSION = "spacetravel.admin";
    /** Largest amount a single give command may hand out. */
    public static final int MAX_GIVE_AMOUNT = 64;

    private final JavaPlugin plugin;
    private final List<Module> modules;
    private final SpaceTravelItemFactory itemFactory;

    /**
     * Creates a new space travel command handler.
     *
     * @param plugin the owning plugin
     * @param modules the configured modules
     * @param itemFactory the item factory used by the give subcommand
     */
    public SpaceTravelCommand(JavaPlugin plugin, List<Module> modules, SpaceTravelItemFactory itemFactory) {
        this.plugin = plugin;
        this.modules = new ArrayList<>(modules);
        this.itemFactory = itemFactory;
    }

    /**
     * Executes the status, reload and give subcommands.
     *
     * <p>Status is open to everyone; reload and give require {@link #ADMIN_PERMISSION}.</p>
     *
     * @param sender the command sender
     * @param command the executed command
     * @param label the alias used
     * @param args the command arguments
     * @return always {@code true}, usage errors are reported to the sender directly
     */
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || "status".equalsIgnoreCase(args[0])) {
            sendStatus(sender);
            return true;
        }
        if (("reload".equalsIgnoreCase(args[0]) || "give".equalsIgnoreCase(args[0]))
                && !sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage("You do not have permission to use this subcommand.");
            return true;
        }
        if ("reload".equalsIgnoreCase(args[0])) {
            plugin.reloadConfig();
            sender.sendMessage("SpaceTravel configuration reloaded.");
            return true;
        }
        if ("give".equalsIgnoreCase(args[0])) {
            handleGive(sender, label, args);
            return true;
        }
        sender.sendMessage("Usage: /" + label + " <status|reload|give>");
        return true;
    }

    /**
     * Suggests subcommands, player names and item keys the sender is allowed to use.
     *
     * @param sender the command sender
     * @param command the command being completed
     * @param alias the alias used
     * @param args the arguments typed so far
     * @return the matching suggestions
     */
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean admin = sender.hasPermission(ADMIN_PERMISSION);
        if (args.length == 1) {
            return (admin ? List.of("status", "reload", "give") : List.of("status")).stream()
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
            if (Bukkit.getOnlinePlayers().stream()
                    .anyMatch(player -> player.getName().equalsIgnoreCase(args[1]))) {
                return getItemKeys().stream()
                        .filter(option -> option.startsWith(args[2].toLowerCase(Locale.ROOT)))
                        .collect(Collectors.toList());
            }
        }
        return List.of();
    }

    private void sendStatus(CommandSender sender) {
        sender.sendMessage("SpaceTravel modules:");
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("modules");
        if (section == null) {
            sender.sendMessage("- No module configuration found.");
            return;
        }
        for (String key : section.getKeys(false)) {
            boolean enabled = plugin.getConfig().getBoolean("modules." + key + ".enabled", true);
            sender.sendMessage("- " + key + ": " + (enabled ? "enabled" : "disabled"));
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
        if (args.length >= 3) {
            Player resolved = Bukkit.getPlayerExact(args[1]);
            if (resolved != null) {
                target = resolved;
                itemIndex = 2;
            }
        }
        if (target == null) {
            if (sender instanceof Player player) {
                target = player;
            } else {
                sender.sendMessage("You must specify an online player.");
                return;
            }
        }
        SpaceTravelItemType type = getItemType(args[itemIndex]);
        if (type == null) {
            sender.sendMessage("Unknown space travel item. Available: " + String.join(", ", getItemKeys()));
            return;
        }
        int amount = 1;
        int amountIndex = itemIndex + 1;
        if (args.length > amountIndex) {
            try {
                amount = Integer.parseInt(args[amountIndex]);
            } catch (NumberFormatException ex) {
                sender.sendMessage("Amount must be a whole number.");
                return;
            }
        }
        if (amount <= 0 || amount > MAX_GIVE_AMOUNT) {
            sender.sendMessage("Amount must be between 1 and " + MAX_GIVE_AMOUNT + ".");
            return;
        }
        Player dropTarget = target;
        int stackSize = Math.max(1, type.getMaterial().getMaxStackSize());
        // Hand items out in legal stack sizes so unstackable items are never merged into one slot.
        for (int remaining = amount; remaining > 0; remaining -= stackSize) {
            ItemStack item = itemFactory.createItem(type);
            item.setAmount(Math.min(stackSize, remaining));
            target.getInventory().addItem(item).values()
                    .forEach(leftover -> dropTarget.getWorld().dropItemNaturally(dropTarget.getLocation(), leftover));
        }
        sender.sendMessage("Gave " + amount + " " + type.getDisplayName() + " to " + target.getName() + ".");
        if (!sender.equals(target)) {
            target.sendMessage("You received " + amount + " " + type.getDisplayName() + ".");
        }
    }

    private SpaceTravelItemType getItemType(String key) {
        String normalized = key.toLowerCase(Locale.ROOT);
        for (SpaceTravelItemType type : SpaceTravelItemType.values()) {
            if (type.getKey().equals(normalized)) {
                return type;
            }
        }
        return null;
    }

    private List<String> getItemKeys() {
        List<String> keys = new ArrayList<>();
        for (SpaceTravelItemType type : SpaceTravelItemType.values()) {
            keys.add(type.getKey());
        }
        return keys;
    }
}
