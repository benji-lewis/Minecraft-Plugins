package uk.greenparty.routines;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import uk.greenparty.GreenPartyPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The {@code /routine} command: inspect and control the councillors' scripted routines.
 *
 * <ul>
 *   <li>{@code /routine list} — all routines with their weight, cooldown and state</li>
 *   <li>{@code /routine info <name>} — a routine's settings and steps</li>
 *   <li>{@code /routine status} — what is running and what the director will do next</li>
 *   <li>{@code /routine trigger <name> [force]} — start a routine now (admin)</li>
 *   <li>{@code /routine stop <npc name|all>} — stop a routine (admin)</li>
 *   <li>{@code /routine auto <on|off>} — switch the autonomous director (admin)</li>
 *   <li>{@code /routine reload} — re-read routines.yml and the routine settings (admin)</li>
 * </ul>
 *
 * <p>What an individual councillor is doing is shown by {@code /npc info <name>}; this class
 * deliberately handles {@code /routine} only.</p>
 */
public class RoutineCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
        List.of("list", "info", "status", "trigger", "stop", "auto", "reload");
    private static final List<String> ADMIN_SUBCOMMANDS = List.of("trigger", "stop", "auto", "reload");

    private final GreenPartyPlugin plugin;

    /**
     * Creates the command.
     *
     * @param plugin the plugin instance
     */
    public RoutineCommand(GreenPartyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        RoutineManager rm = plugin.getRoutineManager();
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (ADMIN_SUBCOMMANDS.contains(sub) && !sender.hasPermission("greenparty.admin")) {
            sender.sendMessage("§cYou don't have permission to control routines.");
            return true;
        }

        switch (sub) {
            case "list"    -> handleList(sender, rm);
            case "info"    -> handleInfo(sender, rm, args);
            case "status"  -> handleStatus(sender, rm);
            case "trigger" -> handleTrigger(sender, rm, args);
            case "stop"    -> handleStop(sender, rm, args);
            case "auto"    -> handleAuto(sender, rm, args);
            case "reload"  -> {
                int count = rm.reload();
                sender.sendMessage("§2Reloaded routines.yml: §a" + count + " §2routines. Running routines were stopped.");
            }
            default        -> sendHelp(sender);
        }
        return true;
    }

    // ─── /routine list ────────────────────────────────────────────────────────

    private void handleList(CommandSender sender, RoutineManager rm) {
        Map<String, Routine> registry = rm.getRoutineRegistry();
        if (registry.isEmpty()) {
            sender.sendMessage("§7No routines registered. Check routines.yml.");
            return;
        }

        List<Routine> running = rm.getRunningRoutines();
        sender.sendMessage("§2§l===== Council Routines =====");
        for (Routine r : registry.values()) {
            String state;
            if (running.contains(r)) {
                state = "§erunning";
            } else if (rm.getCooldownRemaining(r) > 0) {
                state = "§7cooldown " + seconds(rm.getCooldownRemaining(r));
            } else {
                state = "§aready";
            }
            String auto = r.getWeight() > 0 ? "§8weight §7" + r.getWeight() : "§8manual only";
            sender.sendMessage("§2" + r.getName() + " §8[" + state + "§8] " + auto);
            sender.sendMessage("  §7" + r.getDescription());
        }
        sender.sendMessage("§8Use /routine info <name> for details, /routine status for what happens next.");
    }

    // ─── /routine info <name> ─────────────────────────────────────────────────

    private void handleInfo(CommandSender sender, RoutineManager rm, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("§cUsage: /routine info <routine_name>");
            return;
        }

        String name = args[1].toLowerCase(Locale.ROOT);
        Routine routine = rm.getRoutine(name);
        if (routine == null) {
            sender.sendMessage("§cUnknown routine: §7" + name);
            return;
        }

        sender.sendMessage("§2§l===== Routine: " + routine.getName() + " =====");
        sender.sendMessage("§aDescription: §7" + routine.getDescription());
        sender.sendMessage("§aCouncillors: §7" + String.join(", ", routine.getRequiredNpcs()));
        sender.sendMessage("§aPriority: §7" + routine.getPriority()
            + " §8| §aCooldown: §7" + seconds(routine.getCooldownTicks())
            + " §8| §aWeight: §7" + routine.getWeight()
            + " §8| §aDuration: §7~" + seconds(routine.getDurationTicks()));
        if (!routine.getConditions().isEmpty()) {
            sender.sendMessage("§aStart conditions: §7" + String.join(", ", routine.getConditions()));
        }
        sender.sendMessage("§aSteps (" + routine.getSteps().size() + "):");
        int i = 1;
        for (RoutineStep step : routine.getSteps()) {
            sender.sendMessage("  §8" + i + ". §7" + step.describe());
            i++;
        }
    }

    // ─── /routine status ──────────────────────────────────────────────────────

    private void handleStatus(CommandSender sender, RoutineManager rm) {
        sender.sendMessage("§2§l===== Routine Status =====");
        List<Routine> running = rm.getRunningRoutines();
        if (running.isEmpty()) {
            sender.sendMessage("§7Nothing is being performed right now.");
        }
        sender.sendMessage("§7Councillors on duty: §a" + rm.getOnDutyCount()
            + " §8(following the daily roster; see /npc info <name>)");
        for (Routine routine : running) {
            int step = rm.getCurrentStep(routine);
            List<RoutineStep> steps = routine.getSteps();
            sender.sendMessage("§eRunning: §a" + routine.getName() + " §8— step §7"
                + Math.min(step + 1, steps.size()) + "/" + steps.size());
            if (step >= 0 && step < steps.size()) {
                sender.sendMessage("  §8" + steps.get(step).describe());
            }
        }
        if (!rm.isAutoEnabled()) {
            sender.sendMessage("§7Director: §coff §8(routines only start by command)");
        } else if (!running.isEmpty()) {
            sender.sendMessage("§7Director: §aon §8— will pick the next routine after this one and a short break");
        } else {
            sender.sendMessage("§7Director: §aon §8— next pick in about " + seconds(rm.getTicksUntilNextAuto())
                + " while players are in the dimension");
        }
        var debates = plugin.getDebateManager();
        if (debates != null && plugin.getConfig().getBoolean("debates.enabled", true)
                && !debates.isDebateActive() && !debates.isPreDebateCountdown()) {
            sender.sendMessage("§7Next player-voted debate: §8in about " + seconds(debates.getTicksUntilNextDebate())
                + ", when the stage is free");
        }
        sender.sendMessage("§7Councillors walking: §a" + rm.getMover().activeWalks());
    }

    // ─── /routine trigger <name> [force] ──────────────────────────────────────

    private void handleTrigger(CommandSender sender, RoutineManager rm, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("§cUsage: /routine trigger <routine_name> [force]");
            return;
        }

        String name = args[1].toLowerCase(Locale.ROOT);
        boolean force = args.length >= 3 && args[2].equalsIgnoreCase("force");
        RoutineManager.StartResult result = rm.startRoutine(name, -1, force);
        switch (result) {
            case STARTED -> sender.sendMessage("§2Routine '§a" + name + "§2' started.");
            case UNKNOWN_ROUTINE -> {
                sender.sendMessage("§cUnknown routine: §7" + name);
                sender.sendMessage("§8Use /routine list to see available routines.");
            }
            case ON_COOLDOWN, CONDITION_FAILED -> {
                sender.sendMessage("§eRoutine '§a" + name + "§e' did not start: " + result.reason() + ".");
                sender.sendMessage("§8Add §7force§8 to start it anyway: /routine trigger " + name + " force");
            }
            default -> sender.sendMessage("§eRoutine '§a" + name + "§e' did not start: " + result.reason() + ".");
        }
    }

    // ─── /routine stop <npc_name|all> ─────────────────────────────────────────

    private void handleStop(CommandSender sender, RoutineManager rm, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("§cUsage: /routine stop <npc_name|all>");
            return;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("all")) {
            sender.sendMessage("§2Stopped §a" + rm.stopAll() + " §2routine(s).");
            return;
        }

        String npcName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        NpcRoutineState state = rm.getNpcState(npcName);
        if (state.isIdle() || state.getCurrentRoutine().isAmbient()) {
            sender.sendMessage("§7" + npcName + " is not performing anything"
                + (state.isIdle() ? "." : " (only on duty)."));
            return;
        }

        String routineName = state.getCurrentRoutine().getName();
        rm.stopNpcRoutine(npcName);
        sender.sendMessage("§2Stopped routine '§a" + routineName + "§2' for everyone taking part.");
        sender.sendMessage("§8They will go back on duty.");
    }

    // ─── /routine auto <on|off> ───────────────────────────────────────────────

    private void handleAuto(CommandSender sender, RoutineManager rm, String[] args) {
        if (args.length < 2 || !(args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
            sender.sendMessage("§7The director is currently " + (rm.isAutoEnabled() ? "§aon" : "§coff")
                + "§7. Usage: §a/routine auto <on|off>");
            return;
        }
        boolean enable = args[1].equalsIgnoreCase("on");
        rm.setAutoEnabled(enable);
        sender.sendMessage(enable
            ? "§2The director will now start routines on its own while players are in the dimension."
            : "§2The director is off. Routines only start by command until the next restart or reload.");
        sender.sendMessage("§8To make this permanent set routines.auto-schedule.enabled in config.yml.");
    }

    // ─── Tab Completion ───────────────────────────────────────────────────────

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        RoutineManager rm = plugin.getRoutineManager();
        boolean admin = sender.hasPermission("greenparty.admin");

        if (args.length == 1) {
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT)) && (admin || !ADMIN_SUBCOMMANDS.contains(sub))) {
                    completions.add(sub);
                }
            }
        } else if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "trigger", "info" -> rm.getRoutineRegistry().keySet().forEach(name -> {
                    if (name.startsWith(prefix)) completions.add(name);
                });
                case "auto" -> List.of("on", "off").forEach(option -> {
                    if (option.startsWith(prefix)) completions.add(option);
                });
                case "stop" -> {
                    if ("all".startsWith(prefix)) completions.add("all");
                }
                default -> { }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("trigger")
                && "force".startsWith(args[2].toLowerCase(Locale.ROOT))) {
            completions.add("force");
        }
        return completions;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§2§l===== /routine Commands =====");
        sender.sendMessage("§a/routine list §7— all routines and whether they are ready");
        sender.sendMessage("§a/routine info <name> §7— a routine's settings and steps");
        sender.sendMessage("§a/routine status §7— what is running and what comes next");
        if (sender.hasPermission("greenparty.admin")) {
            sender.sendMessage("§c/routine trigger <name> [force] §7— start a routine now");
            sender.sendMessage("§c/routine stop <npc_name|all> §7— stop a running routine");
            sender.sendMessage("§c/routine auto <on|off> §7— switch the autonomous director");
            sender.sendMessage("§c/routine reload §7— re-read routines.yml");
        }
        sender.sendMessage("§8See /npc info <name> for what one councillor is doing.");
    }

    private static String seconds(long ticks) {
        long total = ticks / 20;
        return total >= 120 ? (total / 60) + "m " + (total % 60) + "s" : total + "s";
    }
}
