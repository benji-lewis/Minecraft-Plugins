package uk.greenparty.routines;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.scheduler.BukkitTask;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.routines.steps.GroupSayStep;
import uk.greenparty.routines.steps.ConditionalStep;

import java.util.*;
import java.util.logging.Logger;

/**
 * RoutineManager — The engine that runs all scripted NPC routines.
 *
 * Architecture overview:
 * ┌─────────────────────────────────────────────────┐
 * │  RoutineManager                                 │
 * │  ┌─────────────┐  ┌──────────────────────────┐ │
 * │  │ Routine     │  │ NpcRoutineState (per NPC) │ │
 * │  │ [steps...]  │  │  currentRoutine           │ │
 * │  │             │  │  stepIndex                │ │
 * │  └─────────────┘  │  waitTicks                │ │
 * │                   │  locked                   │ │
 * │                   └──────────────────────────-┘ │
 * │                                                 │
 * │  Each tick: decrement waits, fire next step     │
 * │  NPCScheduleManager paused while locked         │
 * └─────────────────────────────────────────────────┘
 *
 * Thread model: all execution happens on the main server thread via BukkitTask.
 *
 * Integration with NPCScheduleManager:
 *   When a routine locks an NPC, RoutineManager calls
 *   plugin.getNpcScheduleManager().pauseNpc(name) to suppress schedule movement.
 *   On routine completion or interrupt, resumeNpc(name) is called.
 *
 * Priority system:
 *   0  — Normal background schedule
 *   5  — Council routine (overrides normal schedule)
 *   10 — Debate / triggered event
 *   20 — Emergency override
 *
 * A higher-priority routine can preempt a lower-priority running routine.
 *
 * Version 1.0.0 — Initial implementation
 */
public class RoutineManager {

    private final GreenPartyPlugin plugin;
    private final Logger log;

    /** Registry for named locations — replaces (and extends) the static NAMED_LOCATIONS map. */
    private LocationRegistry locationRegistry;

    // ─── Registered Routines ──────────────────────────────────────────────────

    /** All routines loaded from routines.yml, keyed by name. */
    private final Map<String, Routine> routineRegistry = new LinkedHashMap<>();

    // ─── Per-NPC State ────────────────────────────────────────────────────────

    /**
     * Per-NPC execution state, keyed by stripped NPC name.
     * Created lazily when a routine first targets an NPC.
     */
    private final Map<String, NpcRoutineState> npcStates = new HashMap<>();

    /**
     * Movement targets for NPCs executing MOVE_TO steps.
     * Keyed by entity UUID. RoutineManager's tick loop handles movement.
     */
    private final Map<UUID, Location> npcMoveTargets = new HashMap<>();

    // ─── Cooldown Tracking ────────────────────────────────────────────────────

    /** Last completion time (server tick) per routine name, for cooldown checks. */
    private final Map<String, Long> lastRunTick = new HashMap<>();

    // ─── Pending Queue ────────────────────────────────────────────────────────

    /**
     * Routines queued to start after a delay.
     * Entries: [routineName, startAtTick, priority]
     */
    private final List<long[]> pendingQueue = new ArrayList<>();
    // Parallel list of names for pending queue (long[] can't hold String)
    private final List<String> pendingNames = new ArrayList<>();

    // ─── Zone Location Map ────────────────────────────────────────────────────

    /**
     * Named locations for routine steps, resolved relative to world spawn.
     * Populated from config + mirrors NPCScheduleManager zone offsets.
     */
    private static final Map<String, int[]> NAMED_LOCATIONS = new LinkedHashMap<>();
    static {
        NAMED_LOCATIONS.put("council_chamber",    new int[]{  5,  3 });
        NAMED_LOCATIONS.put("compost_processing", new int[]{ 30,  8 });
        NAMED_LOCATIONS.put("tree_farm",          new int[]{-20, 25 });
        NAMED_LOCATIONS.put("recycling_centre",   new int[]{ 15,-30 });
        NAMED_LOCATIONS.put("spawn",              new int[]{  0,  0 });
        // Chamber sub-locations (relative to spawn)
        NAMED_LOCATIONS.put("chamber_presider",   new int[]{  3,  3 });
        NAMED_LOCATIONS.put("chamber_seat_1",     new int[]{  5,  5 });
        NAMED_LOCATIONS.put("chamber_seat_2",     new int[]{  7,  5 });
        NAMED_LOCATIONS.put("chamber_seat_3",     new int[]{  5,  7 });
        NAMED_LOCATIONS.put("chamber_seat_4",     new int[]{  7,  7 });
        NAMED_LOCATIONS.put("chamber_seat_5",     new int[]{  9,  5 });
        NAMED_LOCATIONS.put("chamber_seat_6",     new int[]{  9,  7 });
        // Tree Farm sub-locations
        NAMED_LOCATIONS.put("tree_farm_oak",      new int[]{-20, 25 });
        NAMED_LOCATIONS.put("tree_farm_birch",    new int[]{-22, 28 });
        NAMED_LOCATIONS.put("tree_farm_centre",   new int[]{-19, 26 });
        // Debate positions
        NAMED_LOCATIONS.put("debate_podium_a",    new int[]{  4,  2 });
        NAMED_LOCATIONS.put("debate_podium_b",    new int[]{  8,  2 });
        NAMED_LOCATIONS.put("debate_audience_1",  new int[]{  5, -2 });
        NAMED_LOCATIONS.put("debate_audience_2",  new int[]{  6, -2 });
        NAMED_LOCATIONS.put("debate_audience_3",  new int[]{  7, -2 });
    }

    /** Blocks an NPC walks per tick while executing a MOVE_TO step. */
    static final double WALK_SPEED = 0.22;

    /** Horizontal distance at which a walking NPC is snapped onto its target. */
    static final double ARRIVAL_DISTANCE = 0.3;

    /**
     * NPC names that appeared in earlier bundled routines.yml files but never existed as
     * councillors, mapped to the councillor they were meant to be. Existing servers keep
     * their already-saved routines.yml, so the mapping keeps those routines working.
     */
    private static final Map<String, String> LEGACY_NPC_ALIASES = Map.of(
        "policy director sorrel", "Policy Officer Sedge"
    );

    // ─── Scheduler ────────────────────────────────────────────────────────────

    private BukkitTask tickTask;

    // ─── Constructor ──────────────────────────────────────────────────────────

    /**
     * @param plugin            The plugin instance.
     * @param locationRegistry  The shared LocationRegistry (may be null for backwards
     *                          compatibility, in which case only the static map is used).
     */
    public RoutineManager(GreenPartyPlugin plugin, LocationRegistry locationRegistry) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
        this.locationRegistry = locationRegistry;
        if (locationRegistry != null) {
            locationRegistry.setLogger(log);
        }

        // Load routines from config
        RoutineLoader loader = new RoutineLoader(plugin, this, locationRegistry);
        loader.loadAll();

        // Main tick loop: 1 tick = 50ms
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Legacy no-registry constructor — kept for compile safety if called elsewhere. */
    public RoutineManager(GreenPartyPlugin plugin) {
        this(plugin, null);
    }

    // ─── Main Tick Loop ───────────────────────────────────────────────────────

    private void tick() {
        long currentTick = plugin.getServer().getCurrentTick();

        // 1. Start any pending routines whose delay has elapsed
        processPendingQueue(currentTick);

        // 2. Advance movement for all NPCs with move targets
        tickMovement();

        // 3. Advance each running routine. Only the driver NPC's state executes steps;
        //    followers are locked but passive (otherwise every line fires once per NPC).
        World world = plugin.getDimensionManager().getVerdantWorld();
        if (world == null) return;

        for (Map.Entry<String, NpcRoutineState> entry : new HashMap<>(npcStates).entrySet()) {
            String npcName = entry.getKey();
            NpcRoutineState state = entry.getValue();

            if (!state.isDriver()) continue;

            // Decrement wait timer
            if (state.isWaiting()) {
                state.tickWait();
                continue;
            }

            Routine routine = state.getCurrentRoutine();

            // Find the driver entity. If its chunk unloaded (or it was removed) the routine
            // cannot continue — release every participant so nobody stays paused forever.
            Entity npc = findNpc(npcName);
            if (npc == null) {
                log.warning("[RoutineManager] Driver NPC '" + npcName + "' is no longer loaded — stopping routine '"
                    + routine.getName() + "'.");
                releaseRoutine(routine);
                continue;
            }

            List<RoutineStep> steps = routine.getSteps();

            if (state.getStepIndex() >= steps.size()) {
                completeRoutine(routine);
                continue;
            }

            RoutineStep step = steps.get(state.getStepIndex());

            // Execute the step. A failing step is skipped rather than re-thrown every tick.
            int pauseTicks;
            try {
                pauseTicks = Math.max(0, step.execute(npc, state, this));
            } catch (RuntimeException e) {
                log.warning("[RoutineManager] Step " + state.getStepIndex() + " (" + step.describe()
                    + ") of routine '" + routine.getName() + "' failed: " + e);
                state.setScratch("conditional_skip", 0);
                state.advanceStep(0);
                continue;
            }

            // Handle GroupSayStep re-entrancy:
            // GroupSayStep is executed once per dialogue line. It re-enters until done.
            // When not done: pause, but DON'T advance stepIndex (re-fire same step next time).
            // When done: advance normally.
            if (step instanceof GroupSayStep gss) {
                if (!gss.isDone(state)) {
                    // Still more lines to speak — stay on this step, just pause
                    state.setWaitTicksDirect(pauseTicks);
                } else {
                    // All lines spoken — reset the per-step scratch so a later GROUP_SAY in the
                    // same routine starts from its first line, then advance.
                    gss.reset(state);
                    state.advanceStep(pauseTicks);
                }
            } else {
                // Check if a ConditionalStep set a skip
                int skipSteps = state.getScratchInt("conditional_skip", 0);
                if (skipSteps > 0) {
                    state.setScratch("conditional_skip", 0);
                    // Move past the conditional itself, then skip the N steps after it.
                    state.advanceStep(0);
                    state.skipSteps(skipSteps);
                } else {
                    state.advanceStep(pauseTicks);
                }
            }
        }
    }

    // ─── Routine Lifecycle ────────────────────────────────────────────────────

    /**
     * Start a routine immediately.
     *
     * <p>Required NPCs that are not currently loaded are skipped with a warning; the routine
     * starts as long as at least one of them is present. The first present NPC becomes the
     * <em>driver</em> whose state executes the step list, all others are locked as followers.
     * If any present NPC is mid-routine at the same or higher priority, the start is blocked.</p>
     *
     * @param routineName The routine identifier from the registry
     * @param priority    Override priority (use -1 to use the routine's default)
     * @return true if the routine started successfully
     */
    public boolean startRoutine(String routineName, int priority) {
        Routine routine = routineRegistry.get(routineName);
        if (routine == null) {
            log.warning("[RoutineManager] Unknown routine: " + routineName);
            return false;
        }

        // Check cooldown (a routine that has not run since startup is never on cooldown)
        long currentTick = plugin.getServer().getCurrentTick();
        if (MovementMath.isOnCooldown(lastRunTick.get(routineName), currentTick, routine.getCooldownTicks())) {
            log.info("[RoutineManager] Routine '" + routineName + "' is on cooldown.");
            return false;
        }

        int effectivePriority = (priority >= 0) ? priority : routine.getPriority();

        // Resolve which required NPCs actually exist right now (keyed by their real name)
        List<String> present = new ArrayList<>();
        for (String npcName : routine.getRequiredNpcs()) {
            Entity npc = findNpc(npcName);
            if (npc == null) {
                log.warning("[RoutineManager] Required NPC '" + npcName + "' for routine '" + routineName
                    + "' was not found — continuing without them.");
                continue;
            }
            String key = getNpcDisplayName(npc);
            if (!present.contains(key)) present.add(key);
        }
        if (present.isEmpty()) {
            log.info("[RoutineManager] None of the NPCs required by '" + routineName + "' are loaded — not starting.");
            return false;
        }

        // Check all participating NPCs are available
        for (String npcName : present) {
            NpcRoutineState state = npcStates.computeIfAbsent(npcName, k -> new NpcRoutineState());
            if (!state.isIdle() && state.getPriority() >= effectivePriority) {
                log.info("[RoutineManager] NPC '" + npcName + "' is locked by higher/equal priority routine — blocking start of '" + routineName + "'");
                return false;
            }
        }

        // All clear — interrupt any lower-priority routines (as a whole) and start
        for (String npcName : present) {
            NpcRoutineState state = npcStates.get(npcName);
            if (!state.isIdle()) {
                log.info("[RoutineManager] Interrupting routine '" + state.getCurrentRoutine().getName()
                    + "' (preempted by '" + routineName + "')");
                releaseRoutine(state.getCurrentRoutine());
            }
        }

        boolean driverAssigned = false;
        for (String npcName : present) {
            NpcRoutineState state = npcStates.get(npcName);
            if (!driverAssigned) {
                state.startRoutine(routine, effectivePriority);
                driverAssigned = true;
            } else {
                state.followRoutine(routine, effectivePriority);
            }

            // Tell NPCScheduleManager to stop moving this NPC
            plugin.getNpcScheduleManager().pauseNpc(npcName);
        }

        log.info("[RoutineManager] Started routine: " + routineName
            + " (NPCs: " + present + ")");
        return true;
    }

    /**
     * Stop the routine a specific NPC is taking part in. Because a routine is a group
     * performance, this ends it for every participant and returns them all to the schedule.
     *
     * @param npcName NPC name (colour codes and case are ignored)
     */
    public void stopNpcRoutine(String npcName) {
        NpcRoutineState state = npcStates.get(stateKey(npcName));
        if (state == null || state.isIdle()) return;

        log.info("[RoutineManager] Interrupting routine '" + state.getCurrentRoutine().getName()
            + "' (requested for NPC: " + npcName + ")");
        releaseRoutine(state.getCurrentRoutine());
    }

    private void completeRoutine(Routine routine) {
        log.info("[RoutineManager] Routine '" + routine.getName() + "' completed.");
        lastRunTick.put(routine.getName(), (long) plugin.getServer().getCurrentTick());
        releaseRoutine(routine);
    }

    /**
     * Ends a routine for every NPC taking part in it: clears their state, cancels pending
     * walk targets, makes seated NPCs stand up again and hands them back to the schedule.
     */
    private void releaseRoutine(Routine routine) {
        if (routine == null) return;
        for (Map.Entry<String, NpcRoutineState> entry : npcStates.entrySet()) {
            NpcRoutineState state = entry.getValue();
            if (state.getCurrentRoutine() != routine) continue;

            String npcName = entry.getKey();
            state.interrupt();

            Entity npc = findNpc(npcName);
            if (npc != null) {
                npcMoveTargets.remove(npc.getUniqueId());
                if (npc instanceof LivingEntity living) {
                    living.setSneaking(false);
                }
            }
            plugin.getNpcScheduleManager().resumeNpc(npcName);
        }
    }

    /** Queue a routine to start after a delay. Called by ChainRoutineStep. */
    public void scheduleRoutine(String routineName, int delayTicks, int priority) {
        long startAt = plugin.getServer().getCurrentTick() + delayTicks;
        pendingNames.add(routineName);
        pendingQueue.add(new long[]{startAt, priority});
    }

    private void processPendingQueue(long currentTick) {
        for (int i = pendingQueue.size() - 1; i >= 0; i--) {
            long[] entry = pendingQueue.get(i);
            if (currentTick >= entry[0]) {
                String name = pendingNames.get(i);
                int prio = (int) entry[1];
                startRoutine(name, prio);
                pendingQueue.remove(i);
                pendingNames.remove(i);
            }
        }
    }

    // ─── Movement Tick ────────────────────────────────────────────────────────

    private void tickMovement() {
        Iterator<Map.Entry<UUID, Location>> it = npcMoveTargets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Location> entry = it.next();
            Entity npc = Bukkit.getEntity(entry.getKey());
            Location target = entry.getValue();

            if (npc == null) { it.remove(); continue; }

            Location current = npc.getLocation();
            World world = current.getWorld();
            if (world == null || world != target.getWorld()) { it.remove(); continue; }

            // Arrival is judged horizontally: the walk follows the terrain surface, so a target
            // under a roof (or on a raised floor) could never be reached with a 3D check and the
            // NPC used to jitter above it forever.
            double remaining = MovementMath.horizontalDistance(
                current.getX(), current.getZ(), target.getX(), target.getZ());
            if (remaining <= ARRIVAL_DISTANCE) {
                Location arrival = target.clone();
                arrival.setYaw(current.getYaw());
                arrival.setPitch(0);
                npc.teleport(arrival);
                it.remove(); // Arrived
                continue;
            }

            double[] next = MovementMath.stepTowards(
                current.getX(), current.getZ(), target.getX(), target.getZ(), WALK_SPEED);
            float yaw = MovementMath.yawTowards(current.getX(), current.getZ(), target.getX(), target.getZ());

            int blockX = (int) Math.floor(next[0]);
            int blockZ = (int) Math.floor(next[1]);
            // Never force-load (or generate) chunks just to walk an NPC through them.
            if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) { it.remove(); continue; }

            int blockY = world.getHighestBlockYAt(blockX, blockZ);
            npc.teleport(new Location(world, next[0], blockY + 1, next[1], yaw, 0));
        }
    }

    // ─── NPC Lookup Helpers ───────────────────────────────────────────────────

    /**
     * Find an NPC entity by stripped name. Returns null if not found in the Verdant world.
     * Names used by older bundled routines.yml files are mapped to the councillor that
     * actually exists (see {@link #LEGACY_NPC_ALIASES}).
     *
     * @param name NPC name; colour codes and case are ignored
     * @return the loaded NPC entity, or {@code null}
     */
    public Entity findNpc(String name) {
        if (name == null) return null;
        World world = plugin.getDimensionManager().getVerdantWorld();
        if (world == null) return null;
        String stripped = resolveAlias(name);
        for (Entity e : world.getEntitiesByClass(Villager.class)) {
            if (e.hasMetadata("greenparty_npc")) {
                String npcName = e.getCustomName();
                if (npcName != null && npcName.replaceAll("§.", "").equalsIgnoreCase(stripped)) {
                    return e;
                }
            }
        }
        return null;
    }

    /**
     * Normalises an NPC name from routines.yml or a command: strips colour codes, trims and
     * applies the legacy alias table.
     *
     * @param name the raw name
     * @return the name of the councillor to look up
     */
    static String resolveAlias(String name) {
        String stripped = name.replaceAll("§.", "").trim();
        return LEGACY_NPC_ALIASES.getOrDefault(stripped.toLowerCase(Locale.ROOT), stripped);
    }

    /** Finds the key under which an NPC's state is stored, ignoring case and aliases. */
    private String stateKey(String name) {
        if (name == null) return "";
        String resolved = resolveAlias(name);
        for (String key : npcStates.keySet()) {
            if (key.equalsIgnoreCase(resolved)) return key;
        }
        return resolved;
    }

    public String getNpcDisplayName(Entity npc) {
        if (npc == null) return "Unknown";
        String name = npc.getCustomName();
        if (name == null) return "Unknown";
        return name.replaceAll("§.", "");
    }

    public String getNearbyPlayerName(Entity npc) {
        if (npc == null) return "everyone";
        World world = npc.getWorld();
        for (Player p : world.getPlayers()) {
            if (p.getLocation().distance(npc.getLocation()) < 30) return p.getName();
        }
        return "everyone";
    }

    /** Tell RoutineManager that this NPC should move to the given location. */
    public void setNpcMoveTarget(Entity npc, Location target) {
        npcMoveTargets.put(npc.getUniqueId(), target);
    }

    /** Arm swing animation helper. */
    public void swingArm(Entity entity) {
        if (entity instanceof LivingEntity le) {
            le.swingMainHand();
        }
    }

    // ─── Location Resolution ──────────────────────────────────────────────────

    /**
     * Resolve a location key to a world Location.
     *
     * Resolution order:
     *   1. LocationRegistry (structure-accurate named locations)
     *   2. Static NAMED_LOCATIONS fallback (spawn-relative offsets)
     *   3. Coordinate string "x,y,z"
     *
     * Logs a warning and returns null if no match is found.
     */
    public Location resolveLocation(String key, World world) {
        if (key == null || world == null) return null;

        // 1. Try LocationRegistry first (most accurate — uses real structure coordinates)
        if (locationRegistry != null) {
            Location registryLoc = locationRegistry.getLocation(key);
            if (registryLoc != null) {
                // Ensure the location's world matches (registry stores world by reference)
                if (registryLoc.getWorld() != null) {
                    return registryLoc;
                }
            }
        }

        // 2. Try static named location (spawn-relative fallback)
        int[] offset = NAMED_LOCATIONS.get(key.toLowerCase().replace(" ", "_"));
        if (offset != null) {
            Location spawn = world.getSpawnLocation();
            int x = spawn.getBlockX() + offset[0];
            int z = spawn.getBlockZ() + offset[1];
            int y = world.getHighestBlockYAt(x, z) + 1;
            return new Location(world, x + 0.5, y, z + 0.5);
        }

        // 3. Try coordinate string "x,y,z"
        String[] parts = key.split(",");
        if (parts.length == 3) {
            try {
                double x = Double.parseDouble(parts[0].trim());
                double y = Double.parseDouble(parts[1].trim());
                double z = Double.parseDouble(parts[2].trim());
                return new Location(world, x, y, z);
            } catch (NumberFormatException ignored) {}
        }

        log.warning("[RoutineManager] Unknown location key: '" + key
            + "' — check LocationRegistry or NAMED_LOCATIONS.");
        return null;
    }

    /**
     * Register spawn-relative debate podium locations in the LocationRegistry.
     * Called from GreenPartyPlugin after structures are built and the registry
     * has been populated with structure locations.
     *
     * @param registry The shared LocationRegistry to register into.
     * @param world    The Verdant world (provides spawn location).
     */
    public void registerDebatePodiums(LocationRegistry registry, World world) {
        if (registry == null || world == null) return;

        Location spawn = world.getSpawnLocation();

        registry.registerOffset("debate_podium_a",   spawn, -3, 0,  0);
        registry.registerOffset("debate_podium_b",   spawn,  3, 0,  0);
        registry.registerOffset("debate_audience_1", spawn,  0, 0,  5);
        registry.registerOffset("debate_audience_2", spawn, -5, 0,  0);
        registry.registerOffset("debate_audience_3", spawn,  5, 0,  0);
        registry.registerOffset("debate_audience_4", spawn,  0, 0, -3);

        // Also register "spawn" itself for convenience
        registry.register("spawn", spawn.clone());

        log.info("[RoutineManager] Registered debate podium & audience locations.");
    }

    /** Expose the LocationRegistry for commands that want to inspect it. */
    public LocationRegistry getLocationRegistry() {
        return locationRegistry;
    }

    // ─── Condition Checker ────────────────────────────────────────────────────

    /**
     * Evaluate a named condition for ConditionalStep.
     */
    public boolean checkCondition(String condition, Entity contextNpc) {
        World world = contextNpc.getWorld();
        return switch (condition.toLowerCase()) {
            case "players_online"   -> !world.getPlayers().isEmpty();
            case "players_nearby"   -> isPlayerNearAnyNpc(world, 30);
            case "eco_score_high"   -> getWorldAverageEcoScore(world) > 50;
            case "eco_score_low"    -> getWorldAverageEcoScore(world) < 20;
            case "time_day"         -> world.getTime() < 12000;
            case "time_night"       -> world.getTime() >= 12000;
            case "debate_not_active"-> !plugin.getDebateManager().isDebateActive();
            default -> {
                log.warning("[RoutineManager] Unknown condition: " + condition);
                yield false;
            }
        };
    }

    private boolean isPlayerNearAnyNpc(World world, double radius) {
        for (Player p : world.getPlayers()) {
            for (Entity e : world.getEntities()) {
                if (e.getType() == EntityType.VILLAGER && e.hasMetadata("greenparty_npc")) {
                    if (p.getLocation().distance(e.getLocation()) <= radius) return true;
                }
            }
        }
        return false;
    }

    private double getWorldAverageEcoScore(World world) {
        List<Player> players = world.getPlayers();
        if (players.isEmpty()) return 50; // Default mid-range
        return players.stream()
            .mapToInt(p -> plugin.getEcoScoreManager().getEcoScore(p))
            .average()
            .orElse(50);
    }

    // ─── Registry Access ──────────────────────────────────────────────────────

    public void registerRoutine(Routine routine) {
        routineRegistry.put(routine.getName(), routine);
        log.info("[RoutineManager] Registered routine: " + routine.getName());
    }

    public Map<String, Routine> getRoutineRegistry() {
        return Collections.unmodifiableMap(routineRegistry);
    }

    public Routine getRoutine(String name) {
        return routineRegistry.get(name);
    }

    /**
     * Returns the routine state of an NPC.
     *
     * @param npcName NPC name (colour codes, case and legacy aliases are tolerated)
     * @return the live state, or a fresh idle state if the NPC has never been in a routine
     */
    public NpcRoutineState getNpcState(String npcName) {
        return npcStates.getOrDefault(stateKey(npcName), new NpcRoutineState());
    }

    // ─── Cleanup ──────────────────────────────────────────────────────────────

    /**
     * Stops the tick loop and ends every running routine. Called on plugin disable.
     */
    public void cancelAll() {
        if (tickTask != null) tickTask.cancel();
        pendingQueue.clear();
        pendingNames.clear();
        npcMoveTargets.clear();
        for (NpcRoutineState state : npcStates.values()) {
            if (!state.isIdle()) releaseRoutine(state.getCurrentRoutine());
        }
    }
}
