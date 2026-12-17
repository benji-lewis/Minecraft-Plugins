package uk.greenparty.commands;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.managers.CouncilRoster;
import uk.greenparty.routines.DutyRoster;
import uk.greenparty.routines.NpcRoutineState;
import uk.greenparty.routines.Routine;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.RoutineStep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The {@code /npc} command: everything about one councillor in one place.
 *
 * <p>{@code /npc info <name>} shows where the councillor is, what the routine engine has them
 * doing right now (their duty or a performance) and their daily roster.
 * {@code /npc routine info <name>} is kept as an alias for the same output.</p>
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
        // "/npc routine info <name>" is the old spelling of "/npc info <name>".
        String[] effective = (args.length >= 1 && args[0].equalsIgnoreCase("routine"))
            ? Arrays.copyOfRange(args, 1, args.length)
            : args;

        if (effective.length < 2 || !effective[0].equalsIgnoreCase("info")) {
            sender.sendMessage("§2§l===== NPC Commands =====");
            sender.sendMessage("§a/npc info <npc_name> §7— where a councillor is, what they are doing and their roster");
            return true;
        }

        String query = String.join(" ", Arrays.copyOfRange(effective, 1, effective.length));
        String npcName = resolveName(query);
        if (npcName == null) {
            sender.sendMessage("§cCouncillor not found: §7" + query);
            sender.sendMessage("§8(They may be at a meeting. Or composting. Probably composting.)");
            return true;
        }
        sendInfo(sender, npcName);
        return true;
    }

    private void sendInfo(CommandSender sender, String npcName) {
        RoutineManager routines = plugin.getRoutineManager();
        World world = plugin.getDimensionManager().getVerdantWorld();
        Entity npc = plugin.getNpcManager().findCouncillor(npcName);

        sender.sendMessage("§2§l===== " + npcName + " =====");
        if (npc == null) {
            sender.sendMessage("§aLocation: §7not loaded §8(nobody is near them, or the dimension is empty)");
        } else {
            Location at = npc.getLocation();
            String walking = routines.getMover().isMoving(npc.getUniqueId()) ? " §e(walking)" : "";
            sender.sendMessage("§aLocation: §7" + at.getBlockX() + ", " + at.getBlockY() + ", " + at.getBlockZ() + walking);
        }

        NpcRoutineState state = routines.getNpcState(npcName);
        if (state.isIdle()) {
            sender.sendMessage("§aDoing: §7nothing §8— waiting for the director");
        } else {
            Routine routine = state.getCurrentRoutine();
            if (routine.isAmbient()) {
                sender.sendMessage("§aDoing: §7" + routine.getDescription());
            } else {
                List<RoutineStep> steps = routine.getSteps();
                int step = routines.getCurrentStep(routine);
                sender.sendMessage("§aDoing: §e" + routine.getName() + " §8(" + (state.isFollower() ? "taking part" : "leading")
                    + ", priority " + state.getPriority() + ")");
                sender.sendMessage("§8  " + routine.getDescription());
                if (step >= 0 && step < steps.size()) {
                    sender.sendMessage("§aStep: §7" + (step + 1) + "/" + steps.size() + " §8" + steps.get(step).describe());
                }
            }
        }

        int slot = world == null ? -1 : DutyRoster.hourSlot(world.getGameTime());
        sender.sendMessage("§aDaily roster §8(when not performing)§a:");
        List<DutyRoster.Zone> rota = DutyRoster.rota(npcName);
        for (int i = 0; i < rota.size(); i++) {
            String marker = (i == slot) ? "§e▶ " : "§8  ";
            sender.sendMessage(marker + DutyRoster.slotName(i) + ": §7" + rota.get(i).displayName());
        }
    }

    /** Matches a typed name (or part of one) against the council roster. */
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
