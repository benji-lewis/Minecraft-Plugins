package uk.greenparty.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.managers.CouncilRoster;
import uk.greenparty.routines.NpcRoutineState;
import uk.greenparty.routines.Routine;
import uk.greenparty.routines.RoutineStep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The {@code /npc} command: everything about one councillor in one place.
 *
 * <p>{@code /npc info <name>} shows where the councillor is, their daily schedule and the
 * routine they are performing, if any. {@code /npc routine info <name>} is kept as an alias
 * for the same output; it used to be answered by a second implementation inside the
 * {@code /routine} command.</p>
 */
public class NpcCommand implements CommandExecutor, TabCompleter {

    private final GreenPartyPlugin plugin;

    /**
     * Creates the command.
     *
     * @param plugin the plugin instance
     */
    public NpcCommand(GreenPartyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cThis command can only be used by players.");
            return true;
        }

        // "/npc routine info <name>" is the old spelling of "/npc info <name>".
        String[] effective = (args.length >= 1 && args[0].equalsIgnoreCase("routine"))
            ? Arrays.copyOfRange(args, 1, args.length)
            : args;

        if (effective.length < 2 || !effective[0].equalsIgnoreCase("info")) {
            player.sendMessage("§2§l===== NPC Commands =====");
            player.sendMessage("§a/npc info <npc_name> §7— where a councillor is, their schedule and current routine");
            return true;
        }

        // The schedule manager expects the arguments as ["npc", "info", name...]
        String[] scheduleArgs = new String[effective.length + 1];
        scheduleArgs[0] = "npc";
        System.arraycopy(effective, 0, scheduleArgs, 1, effective.length);
        plugin.getNpcScheduleManager().handleNpcInfoCommand(player, scheduleArgs);

        sendRoutineState(player, String.join(" ", Arrays.copyOfRange(effective, 1, effective.length)));
        return true;
    }

    /** Appends the councillor's routine state to the schedule information. */
    private void sendRoutineState(Player player, String query) {
        String npcName = resolveName(query);
        if (npcName == null) {
            return; // the schedule output has already said the councillor was not found
        }
        NpcRoutineState state = plugin.getRoutineManager().getNpcState(npcName);
        if (state.isIdle()) {
            player.sendMessage("§aRoutine: §7none §8— following the daily schedule");
            return;
        }

        Routine routine = state.getCurrentRoutine();
        List<RoutineStep> steps = routine.getSteps();
        int step = plugin.getRoutineManager().getCurrentStep(routine);
        player.sendMessage("§aRoutine: §e" + routine.getName() + " §8(" + (state.isFollower() ? "taking part" : "leading")
            + ", priority " + state.getPriority() + ")");
        player.sendMessage("§8  " + routine.getDescription());
        if (step >= 0 && step < steps.size()) {
            player.sendMessage("§aStep: §7" + (step + 1) + "/" + steps.size() + " §8" + steps.get(step).describe());
        }
    }

    /** Matches a typed name against the roster the same way the schedule lookup does. */
    private static String resolveName(String query) {
        String wanted = query.toLowerCase(Locale.ROOT);
        for (String name : CouncilRoster.NAMES) {
            if (name.toLowerCase(Locale.ROOT).contains(wanted)) return name;
        }
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            if ("info".startsWith(args[0].toLowerCase(Locale.ROOT))) completions.add("info");
        } else if (args.length >= 2 && args[0].equalsIgnoreCase("info")) {
            String typed = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).toLowerCase(Locale.ROOT);
            for (String name : CouncilRoster.NAMES) {
                if (!name.toLowerCase(Locale.ROOT).startsWith(typed)) continue;
                // Offer the rest of the name from the word being typed onwards.
                String[] words = name.split(" ");
                int from = Math.min(args.length - 2, words.length - 1);
                completions.add(String.join(" ", Arrays.copyOfRange(words, from, words.length)));
            }
        }
        return completions;
    }
}
