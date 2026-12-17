package uk.greenparty.routines;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.scheduler.BukkitTask;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.routines.pathing.PathNode;
import uk.greenparty.routines.pathing.WorldWalkGrid;
import uk.greenparty.routines.steps.GroupSayStep;
import uk.greenparty.routines.steps.MoveToStep;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * RoutineManager — the engine that runs the councillors' scripted routines.
 *
 * <p><b>Execution.</b> A routine is a list of {@link RoutineStep}s performed by a group of
 * councillors. One of them is the <em>driver</em> whose {@link NpcRoutineState} walks through
 * the step list; the others are locked as followers. All work happens on the main server
 * thread, once per tick.</p>
 *
 * <p><b>Movement.</b> MOVE_TO steps hand councillors to the shared {@link NpcMover}, which
 * walks them along a real path. Consecutive MOVE_TO steps start everyone walking together and
 * the script holds at the next other step until they have arrived.</p>
 *
 * <p><b>Autonomy.</b> A built-in director starts routines by itself while players are in the
 * dimension: after a random pause it draws one of the eligible routines (weight above zero,
 * off cooldown, start conditions met, every councillor loaded and free) in proportion to
 * their weights. Routines that overrun are stopped by a watchdog, and the chunks the
 * councillors perform in are kept loaded while anyone is there to watch.</p>
 *
 * <p><b>Priorities.</b> 0 normal, 5 council routine, 10 debate, 20 emergency. A routine can
 * pre-empt a running routine of lower priority.</p>
 *
 * <p>While a councillor is in a routine the daily schedule ({@code NPCScheduleManager}) leaves
 * them alone; they are handed back when the routine ends.</p>
 */
public class RoutineManager {

    /** Why a routine did or did not start. */
    public enum StartResult {
        /** The routine is now running. */
        STARTED("started"),
        /** No routine has that name. */
        UNKNOWN_ROUTINE("there is no routine with that name"),
        /** The routine ran too recently. */
        ON_COOLDOWN("it is on cooldown"),
        /** One of the routine's start conditions does not hold. */
        CONDITION_FAILED("one of its start conditions is not met"),
        /** None (or, for the director, not all) of its councillors are loaded. */
        NPCS_MISSING("its councillors are not loaded"),
        /** A councillor is in a routine of the same or higher priority, or in a debate. */
        NPCS_BUSY("its councillors are busy");

        private final String reason;

        StartResult(String reason) {
            this.reason = reason;
        }

        /**
         * Returns a short explanation suitable for a chat message.
         *
         * @return the reason in plain words
         */
        public String reason() {
            return reason;
        }
    }

    private final GreenPartyPlugin plugin;
    private final Logger log;

    /** Registry for named locations. */
    private final LocationRegistry locationRegistry;

    /** Walks councillors along paths; shared with the daily schedule. */
    private final NpcMover mover;

    // ─── Registered Routines ──────────────────────────────────────────────────

    /** All routines loaded from routines.yml, keyed by name. */
    private final Map<String, Routine> routineRegistry = new LinkedHashMap<>();

    // ─── Per-NPC State ────────────────────────────────────────────────────────

    /**
     * Per-NPC execution state, keyed by stripped NPC name.
     * Created lazily when a routine first targets an NPC.
     */
    private final Map<String, NpcRoutineState> npcStates = new HashMap<>();

    /** Councillors each running routine is waiting for before its next non-movement step. */
    private final Map<Routine, Set<UUID>> awaitedWalkers = new HashMap<>();

    /**
     * Block columns already promised to a councillor in each routine's current round of
     * MOVE_TO steps, so several councillors sent to one named location stand side by side
     * instead of inside each other.
     */
    private final Map<Routine, Set<Long>> claimedSpots = new HashMap<>();

    /** Where to look for a free spot next to an occupied one, nearest first. */
    private static final int[][] SPOT_OFFSETS = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1},
        {2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 1}, {-2, 1}, {2, -1}, {-2, -1},
        {1, 2}, {-1, 2}, {1, -2}, {-1, -2}
    };

    /** Server tick at which each running routine started, for the overrun watchdog. */
    private final Map<Routine, Long> startedTick = new HashMap<>();

    // ─── Cooldown Tracking ────────────────────────────────────────────────────

    /** Last completion time (server tick) per routine name, for cooldown checks. */
    private final Map<String, Long> lastRunTick = new HashMap<>();

    // ─── Pending Queue ────────────────────────────────────────────────────────

    /** A routine queued to start after a delay (see {@link #scheduleRoutine}). */
    private record Pending(String name, long startAt, int priority) {
    }

    private final List<Pending> pendingQueue = new ArrayList<>();

    /** How long a queued routine keeps retrying while its councillors are still busy. */
    private static final long PENDING_RETRY_TICKS = 200L;

    /** Blocks an NPC walks per tick while executing a MOVE_TO step (default). */
    static final double WALK_SPEED = 0.22;

    /**
     * NPC names that appeared in earlier bundled routines.yml files but never existed as
     * councillors, mapped to the councillor they were meant to be. Existing servers keep
     * their already-saved routines.yml, so the mapping keeps those routines working.
     */
    private static final Map<String, String> LEGACY_NPC_ALIASES = Map.of(
        "policy director sorrel", "Policy Officer Sedge"
    );

    // ─── Director (autonomous scheduling) ─────────────────────────────────────

    /** How often the director, the watchdog and the chunk keeper run. */
    private static final long DIRECTOR_INTERVAL_TICKS = 20L;

    /** How long the director waits before trying again when nothing was eligible. */
    private static final long DIRECTOR_RETRY_TICKS = 200L;

    /** Upper bound on chunks kept loaded for the councillors. */
    private static final int MAX_KEPT_CHUNKS = 400;

    private final Random random = new Random();
    private boolean autoEnabled;
    private long autoFirstDelayTicks;
    private long autoMinGapTicks;
    private long autoMaxGapTicks;
    private long nextAutoTick;
    private boolean directorSawActivity;
    private String lastAutoRoutine;
    private double walkSpeed = WALK_SPEED;

    private boolean keepChunksLoaded;
    private final Set<Long> keptChunks = new HashSet<>();
    private int keptForRegistrySize = -1;

    // ─── Scheduler ────────────────────────────────────────────────────────────

    private final BukkitTask tickTask;

    // ─── Constructor ──────────────────────────────────────────────────────────

    /**
     * Creates the manager, loads {@code routines.yml} and starts the tick loop.
     *
     * @param plugin           the plugin instance
     * @param locationRegistry the shared location registry
     * @param mover            the shared councillor mover
     */
    public RoutineManager(GreenPartyPlugin plugin, LocationRegistry locationRegistry, NpcMover mover) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
        this.locationRegistry = locationRegistry;
        this.mover = mover;
        locationRegistry.setLogger(log);

        loadSettings();
        new RoutineLoader(plugin, this, locationRegistry).loadAll();

        nextAutoTick = plugin.getServer().getCurrentTick() + autoFirstDelayTicks;

        // Main tick loop: 1 tick = 50ms
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void loadSettings() {
        var config = plugin.getConfig();
        autoEnabled = config.getBoolean("routines.auto-schedule.enabled", true);
        autoFirstDelayTicks = Math.max(0, config.getLong("routines.auto-schedule.first-delay-ticks", 600L));
        autoMinGapTicks = Math.max(0, config.getLong("routines.auto-schedule.min-gap-ticks", 1200L));
        autoMaxGapTicks = Math.max(autoMinGapTicks, config.getLong("routines.auto-schedule.max-gap-ticks", 3600L));
        keepChunksLoaded = config.getBoolean("routines.keep-chunks-loaded", true);
        double speed = config.getDouble("routines.walk-speed", WALK_SPEED);
        walkSpeed = (speed > 0 && speed <= 1.0) ? speed : WALK_SPEED;
    }

    // ─── Main Tick Loop ───────────────────────────────────────────────────────

    private void tick() {
        long currentTick = plugin.getServer().getCurrentTick();

        // 1. Start any pending routines whose delay has elapsed
        processPendingQueue(currentTick);

        // 2. Advance every walking councillor (routines and the daily schedule alike)
        mover.tick();

        // 3. Once a second: watchdog, chunk keeping and the autonomous director
        if (currentTick % DIRECTOR_INTERVAL_TICKS == 0) {
            directorTick(currentTick);
        }

        // 4. Advance each running routine. Only the driver NPC's state executes steps;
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
                // Let the last walkers arrive before the routine counts as finished.
                if (stillWalking(routine)) continue;
                completeRoutine(routine);
                continue;
            }

            RoutineStep step = steps.get(state.getStepIndex());

            // Movement barrier: MOVE_TO steps run back to back so everyone sets off together,
            // and the script holds here until they have all arrived.
            if (!(step instanceof MoveToStep) && stillWalking(routine)) {
                continue;
            }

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

    /** Returns whether a routine is still waiting for councillors it sent walking. */
    private boolean stillWalking(Routine routine) {
        Set<UUID> walkers = awaitedWalkers.get(routine);
        if (walkers == null) return false;
        walkers.removeIf(id -> !mover.isMoving(id));
        if (walkers.isEmpty()) {
            awaitedWalkers.remove(routine);
            claimedSpots.remove(routine); // everyone has arrived: the next round starts afresh
            return false;
        }
        return true;
    }

    // ─── Director ─────────────────────────────────────────────────────────────

    /**
     * Runs once a second: stops overrunning routines, keeps the performance area loaded and,
     * when the councillors are free, starts the next routine on its own.
     */
    private void directorTick(long currentTick) {
        World world = plugin.getDimensionManager().getVerdantWorld();
        boolean audience = world != null && !world.getPlayers().isEmpty();

        updateKeptChunks(world, audience);

        // Watchdog: a routine that has run far beyond its expected duration is stuck.
        for (Routine routine : getRunningRoutines()) {
            Long started = startedTick.get(routine);
            if (started != null && RoutineScheduler.hasOverrun(started, currentTick, routine.getDurationTicks())) {
                log.warning("[RoutineManager] Routine '" + routine.getName() + "' has run for "
                    + (currentTick - started) / 20 + "s (expected ~" + routine.getDurationTicks() / 20
                    + "s) — stopping it.");
                releaseRoutine(routine);
            }
        }

        if (!autoEnabled) return;

        if (!audience) {
            // Nobody to perform for. When someone arrives, give them a moment first.
            nextAutoTick = Math.max(nextAutoTick, currentTick + DIRECTOR_RETRY_TICKS);
            return;
        }

        if (!getRunningRoutines().isEmpty() || !pendingQueue.isEmpty()) {
            directorSawActivity = true;
            return;
        }
        if (directorSawActivity) {
            // A performance (triggered by anyone) just ended: take a break before the next.
            directorSawActivity = false;
            nextAutoTick = currentTick + RoutineScheduler.nextGap(autoMinGapTicks, autoMaxGapTicks, random);
            return;
        }
        if (currentTick < nextAutoTick) return;

        List<RoutineScheduler.Candidate> candidates = new ArrayList<>();
        for (Routine routine : routineRegistry.values()) {
            if (checkStart(routine, routine.getPriority(), false, true) == StartResult.STARTED) {
                candidates.add(new RoutineScheduler.Candidate(routine.getName(), routine.getWeight()));
            }
        }
        String choice = RoutineScheduler.pick(candidates, lastAutoRoutine, random);
        if (choice == null) {
            nextAutoTick = currentTick + DIRECTOR_RETRY_TICKS;
            return;
        }

        if (startRoutine(choice, -1, false) == StartResult.STARTED) {
            lastAutoRoutine = choice;
            log.info("[RoutineManager] Director started routine '" + choice + "'.");
        } else {
            nextAutoTick = currentTick + DIRECTOR_RETRY_TICKS;
        }
    }

    /**
     * Keeps the chunks that contain routine locations loaded while players are in the
     * dimension, so councillors can walk to a building nobody is standing next to. All
     * tickets are dropped again when the dimension empties.
     */
    private void updateKeptChunks(World world, boolean audience) {
        if (world == null) return;
        boolean wanted = keepChunksLoaded && audience && locationRegistry.size() > 0;
        if (!wanted) {
            releaseKeptChunks(world);
            return;
        }
        if (keptForRegistrySize == locationRegistry.size()) return; // already up to date

        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Location loc : locationRegistry.snapshot().values()) {
            if (loc.getWorld() != world) continue;
            minX = Math.min(minX, (loc.getBlockX() >> 4) - 1);
            maxX = Math.max(maxX, (loc.getBlockX() >> 4) + 1);
            minZ = Math.min(minZ, (loc.getBlockZ() >> 4) - 1);
            maxZ = Math.max(maxZ, (loc.getBlockZ() >> 4) + 1);
        }
        releaseKeptChunks(world);
        keptForRegistrySize = locationRegistry.size();
        if (minX > maxX) return;

        long count = (long) (maxX - minX + 1) * (maxZ - minZ + 1);
        if (count > MAX_KEPT_CHUNKS) {
            log.warning("[RoutineManager] Routine locations span " + count + " chunks — too many to keep loaded."
                + " Councillors will only walk through chunks that players have loaded.");
            return;
        }
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (world.addPluginChunkTicket(cx, cz, plugin)) {
                    keptChunks.add(((long) cx << 32) | (cz & 0xFFFFFFFFL));
                }
            }
        }
    }

    private void releaseKeptChunks(World world) {
        for (long key : keptChunks) {
            world.removePluginChunkTicket((int) (key >> 32), (int) key, plugin);
        }
        keptChunks.clear();
        keptForRegistrySize = -1;
    }

    // ─── Routine Lifecycle ────────────────────────────────────────────────────

    /**
     * Starts a routine immediately, respecting its cooldown and start conditions.
     *
     * @param routineName the routine identifier from the registry
     * @param priority    override priority (use -1 to use the routine's default)
     * @return {@code true} if the routine started
     */
    public boolean startRoutine(String routineName, int priority) {
        return startRoutine(routineName, priority, false) == StartResult.STARTED;
    }

    /**
     * Starts a routine immediately.
     *
     * <p>Required NPCs that are not currently loaded are skipped; the routine starts as long
     * as at least one of them is present. The first present NPC becomes the <em>driver</em>
     * whose state executes the step list, all others are locked as followers. If any present
     * NPC is mid-routine at the same or higher priority, the start is blocked.</p>
     *
     * @param routineName the routine identifier from the registry
     * @param priority    override priority (use -1 to use the routine's default)
     * @param force       skip the cooldown and the start conditions (an admin insisting)
     * @return what happened
     */
    public StartResult startRoutine(String routineName, int priority, boolean force) {
        Routine routine = routineRegistry.get(routineName);
        if (routine == null) {
            log.warning("[RoutineManager] Unknown routine: " + routineName);
            return StartResult.UNKNOWN_ROUTINE;
        }

        int effectivePriority = (priority >= 0) ? priority : routine.getPriority();
        StartResult check = checkStart(routine, effectivePriority, force, false);
        if (check != StartResult.STARTED) {
            log.fine("[RoutineManager] Routine '" + routineName + "' not started: " + check.reason());
            return check;
        }

        List<String> present = presentNpcs(routine);

        // All clear — interrupt any lower-priority routines (as a whole) and start
        for (String npcName : present) {
            NpcRoutineState state = npcStates.computeIfAbsent(npcName, k -> new NpcRoutineState());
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

            // Tell NPCScheduleManager to stop moving this NPC, and stop any walk in progress
            plugin.getNpcScheduleManager().pauseNpc(npcName);
            Entity npc = findNpc(npcName);
            if (npc != null) mover.cancel(npc.getUniqueId());
        }
        startedTick.put(routine, (long) plugin.getServer().getCurrentTick());

        log.info("[RoutineManager] Started routine: " + routineName
            + " (NPCs: " + present + ")");
        return StartResult.STARTED;
    }

    /**
     * Decides whether a routine could start right now, without starting it.
     *
     * @param routine           the routine
     * @param effectivePriority the priority it would run at
     * @param force             ignore the cooldown and the start conditions
     * @param forDirector       apply the director's stricter rules: the routine must have a
     *                          weight, every councillor must be loaded and none may be busy
     * @return {@link StartResult#STARTED} if it can start, otherwise the reason it cannot
     */
    private StartResult checkStart(Routine routine, int effectivePriority, boolean force, boolean forDirector) {
        if (forDirector && routine.getWeight() <= 0) {
            return StartResult.CONDITION_FAILED;
        }

        // Cooldown (a routine that has not run since startup is never on cooldown)
        long currentTick = plugin.getServer().getCurrentTick();
        if (!force && MovementMath.isOnCooldown(lastRunTick.get(routine.getName()), currentTick,
                routine.getCooldownTicks())) {
            return StartResult.ON_COOLDOWN;
        }

        World world = plugin.getDimensionManager().getVerdantWorld();
        if (world == null) {
            return StartResult.NPCS_MISSING;
        }
        if (!force) {
            for (String condition : routine.getConditions()) {
                if (!checkCondition(condition, world)) return StartResult.CONDITION_FAILED;
            }
            // An automatic show never competes with a live player-voted debate.
            if (forDirector && !checkCondition("debate_not_active", world)) return StartResult.CONDITION_FAILED;
        }

        // Resolve which required NPCs actually exist right now (keyed by their real name)
        List<String> present = presentNpcs(routine);
        if (present.isEmpty() || (forDirector && present.size() < new HashSet<>(routine.getRequiredNpcs()).size())) {
            return StartResult.NPCS_MISSING;
        }

        for (String npcName : present) {
            NpcRoutineState state = npcStates.get(npcName);
            boolean inRoutine = state != null && !state.isIdle();
            if (inRoutine && (forDirector || state.getPriority() >= effectivePriority)) {
                return StartResult.NPCS_BUSY;
            }
            // Paused without being in a routine means another system (a debate) is using them.
            if (forDirector && !inRoutine && plugin.getNpcScheduleManager().isNpcPaused(npcName)) {
                return StartResult.NPCS_BUSY;
            }
        }
        return StartResult.STARTED;
    }

    /** The routine's councillors that are loaded right now, by display name, without duplicates. */
    private List<String> presentNpcs(Routine routine) {
        List<String> present = new ArrayList<>();
        for (String npcName : routine.getRequiredNpcs()) {
            Entity npc = findNpc(npcName);
            if (npc == null) continue;
            String key = getNpcDisplayName(npc);
            if (!present.contains(key)) present.add(key);
        }
        return present;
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

    /**
     * Stops every running routine and forgets queued ones.
     *
     * @return how many routines were stopped
     */
    public int stopAll() {
        List<Routine> running = getRunningRoutines();
        running.forEach(this::releaseRoutine);
        pendingQueue.clear();
        return running.size();
    }

    private void completeRoutine(Routine routine) {
        log.info("[RoutineManager] Routine '" + routine.getName() + "' completed.");
        lastRunTick.put(routine.getName(), (long) plugin.getServer().getCurrentTick());
        releaseRoutine(routine);
    }

    /**
     * Ends a routine for every NPC taking part in it: clears their state, cancels their
     * walks, makes seated NPCs stand up again and hands them back to the schedule.
     */
    private void releaseRoutine(Routine routine) {
        if (routine == null) return;
        awaitedWalkers.remove(routine);
        claimedSpots.remove(routine);
        startedTick.remove(routine);
        for (Map.Entry<String, NpcRoutineState> entry : npcStates.entrySet()) {
            NpcRoutineState state = entry.getValue();
            if (state.getCurrentRoutine() != routine) continue;

            String npcName = entry.getKey();
            state.interrupt();

            Entity npc = findNpc(npcName);
            if (npc != null) {
                mover.cancel(npc.getUniqueId());
                if (npc instanceof LivingEntity living) {
                    living.setSneaking(false);
                }
            }
            plugin.getNpcScheduleManager().resumeNpc(npcName);
        }
    }

    /**
     * Queues a routine to start after a delay. Called by ChainRoutineStep. If the routine's
     * councillors are still busy when the delay ends (typically with the routine that queued
     * it, which is on its last step), the start is retried for a few seconds.
     *
     * @param routineName the routine to start
     * @param delayTicks  how long to wait
     * @param priority    the priority to run at
     */
    public void scheduleRoutine(String routineName, int delayTicks, int priority) {
        long startAt = plugin.getServer().getCurrentTick() + Math.max(0, delayTicks);
        pendingQueue.add(new Pending(routineName, startAt, priority));
    }

    private void processPendingQueue(long currentTick) {
        for (int i = pendingQueue.size() - 1; i >= 0; i--) {
            Pending pending = pendingQueue.get(i);
            if (currentTick < pending.startAt()) continue;

            StartResult result = startRoutine(pending.name(), pending.priority(), false);
            boolean retry = result == StartResult.NPCS_BUSY
                && currentTick - pending.startAt() < PENDING_RETRY_TICKS;
            if (!retry) {
                if (result != StartResult.STARTED) {
                    log.info("[RoutineManager] Queued routine '" + pending.name() + "' was dropped: "
                        + result.reason() + ".");
                }
                pendingQueue.remove(i);
            }
        }
    }

    // ─── Movement ─────────────────────────────────────────────────────────────

    /**
     * Sets a councillor walking to a location along a path. If another councillor of the
     * same routine has already been sent to that spot, a free spot right next to it is used.
     *
     * @param npc     the councillor
     * @param target  the destination
     * @param routine the routine the walk belongs to, or {@code null}
     * @param wait    whether the routine should hold its script until the councillor arrives
     */
    public void walkNpc(Entity npc, Location target, Routine routine, boolean wait) {
        if (npc == null || target == null) return;
        Location destination = routine == null ? target : claimSpot(routine, target);
        mover.walkTo(npc, destination, walkSpeed);
        if (routine != null && wait && mover.isMoving(npc.getUniqueId())) {
            awaitedWalkers.computeIfAbsent(routine, k -> new HashSet<>()).add(npc.getUniqueId());
        }
    }

    /** Reserves the target's block column for one councillor, or the nearest free one beside it. */
    private Location claimSpot(Routine routine, Location target) {
        Set<Long> claimed = claimedSpots.computeIfAbsent(routine, k -> new HashSet<>());
        if (claimed.add(columnKey(target.getBlockX(), target.getBlockZ()))) {
            return target;
        }
        World world = target.getWorld();
        if (world == null || !world.isChunkLoaded(target.getBlockX() >> 4, target.getBlockZ() >> 4)) {
            return target;
        }
        WorldWalkGrid grid = new WorldWalkGrid(world);
        int y = (int) Math.floor(target.getY() + 0.01);
        for (int[] offset : SPOT_OFFSETS) {
            int x = target.getBlockX() + offset[0];
            int z = target.getBlockZ() + offset[1];
            if (claimed.contains(columnKey(x, z))) continue;
            PathNode cell = grid.nearestStandable(x, y, z, 0, 1);
            if (cell != null) {
                claimed.add(columnKey(x, z));
                return new Location(world, x + 0.5, grid.feetY(x, cell.y(), z), z + 0.5);
            }
        }
        return target; // nowhere free nearby: share the spot
    }

    private static long columnKey(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    /**
     * Puts a councillor at a location instantly, on the nearest spot they can stand on.
     *
     * @param npc    the councillor
     * @param target the destination
     */
    public void placeNpc(Entity npc, Location target) {
        if (npc == null || target == null || target.getWorld() == null) return;
        mover.cancel(npc.getUniqueId());
        Location destination = snapToStandable(target);
        destination.setYaw(npc.getLocation().getYaw());
        npc.teleport(destination);
    }

    /**
     * Moves a location onto the nearest cell a councillor can stand in, if its chunk is
     * loaded and there is one within a couple of blocks; otherwise returns it unchanged.
     *
     * @param location the wanted location
     * @return a copy on standable ground where possible
     */
    public static Location snapToStandable(Location location) {
        World world = location.getWorld();
        if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) {
            return location.clone();
        }
        WorldWalkGrid grid = new WorldWalkGrid(world);
        PathNode cell = grid.nearestStandable(location.getBlockX(),
            (int) Math.floor(location.getY() + 0.01), location.getBlockZ(), 2, 3);
        if (cell == null) {
            return location.clone();
        }
        boolean sameColumn = cell.x() == location.getBlockX() && cell.z() == location.getBlockZ();
        return new Location(world,
            sameColumn ? location.getX() : cell.x() + 0.5,
            grid.feetY(cell.x(), cell.y(), cell.z()),
            sameColumn ? location.getZ() : cell.z() + 0.5,
            location.getYaw(), location.getPitch());
    }

    /**
     * Returns the shared councillor mover.
     *
     * @return the mover
     */
    public NpcMover getMover() {
        return mover;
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

    /** Arm swing animation helper. */
    public void swingArm(Entity entity) {
        if (entity instanceof LivingEntity le) {
            le.swingMainHand();
        }
    }

    // ─── Location Resolution ──────────────────────────────────────────────────

    /**
     * Resolves a location key to a world location.
     *
     * <p>Resolution order: the {@link LocationRegistry} (the real spots inside the built
     * structures), then the spawn-relative stand-ins from {@link KnownLocations} (used until
     * the structures exist), then a literal {@code "x,y,z"} string.</p>
     *
     * @param key   the location name or coordinate string
     * @param world the world the caller is in
     * @return the location, or {@code null} (with a warning) if the key is unknown
     */
    public Location resolveLocation(String key, World world) {
        if (key == null || world == null) return null;

        // 1. LocationRegistry (most accurate — uses real structure coordinates)
        Location registryLoc = locationRegistry.getLocation(key);
        if (registryLoc != null && registryLoc.getWorld() != null) {
            return registryLoc;
        }

        // 2. Spawn-relative stand-in on the surface
        int[] offset = KnownLocations.fallbackOffset(key);
        if (offset != null) {
            Location spawn = world.getSpawnLocation();
            int x = spawn.getBlockX() + offset[0];
            int z = spawn.getBlockZ() + offset[1];
            int y = world.isChunkLoaded(x >> 4, z >> 4) ? world.getHighestBlockYAt(x, z) + 1 : spawn.getBlockY();
            return new Location(world, x + 0.5, y, z + 0.5);
        }

        // 3. Coordinate string "x,y,z"
        String[] parts = key.split(",");
        if (parts.length == 3) {
            try {
                double x = Double.parseDouble(parts[0].trim());
                double y = Double.parseDouble(parts[1].trim());
                double z = Double.parseDouble(parts[2].trim());
                return new Location(world, x, y, z);
            } catch (NumberFormatException ignored) {
                // fall through to the warning
            }
        }

        log.warning("[RoutineManager] Unknown location key: '" + key + "' — see /location list.");
        return null;
    }

    /**
     * Registers the spawn-area locations (the spawn point itself and the debate podium and
     * audience positions) in the registry, each on ground a councillor can stand on.
     *
     * @param registry the shared registry
     * @param world    the Verdant world
     */
    public void registerSpawnLocations(LocationRegistry registry, World world) {
        if (registry == null || world == null) return;

        Location spawn = world.getSpawnLocation();
        int registered = 0;
        for (String name : KnownLocations.names()) {
            if (!name.equals("spawn") && !name.startsWith("debate_")) continue;
            int[] offset = KnownLocations.fallbackOffset(name);
            Location wanted = new Location(world,
                spawn.getBlockX() + offset[0] + 0.5, spawn.getBlockY(), spawn.getBlockZ() + offset[1] + 0.5);
            registry.register(name, snapToStandable(wanted));
            registered++;
        }
        log.info("[RoutineManager] Registered " + registered + " spawn-area locations.");
    }

    /** Expose the LocationRegistry for commands that want to inspect it. */
    public LocationRegistry getLocationRegistry() {
        return locationRegistry;
    }

    // ─── Condition Checker ────────────────────────────────────────────────────

    /**
     * Evaluates a named condition for a CONDITIONAL step.
     *
     * @param condition  the condition name (see {@link RoutineConditions})
     * @param contextNpc the councillor executing the step
     * @return whether the condition holds; unknown conditions are {@code false}
     */
    public boolean checkCondition(String condition, Entity contextNpc) {
        return checkCondition(condition, contextNpc.getWorld());
    }

    /**
     * Evaluates a named condition against a world.
     *
     * @param condition the condition name (see {@link RoutineConditions})
     * @param world     the world to evaluate it in
     * @return whether the condition holds; unknown conditions are {@code false}
     */
    public boolean checkCondition(String condition, World world) {
        return switch (condition.trim().toLowerCase(Locale.ROOT)) {
            case "players_online"    -> !world.getPlayers().isEmpty();
            case "players_nearby"    -> isPlayerNearAnyNpc(world, 30);
            case "eco_score_high"    -> getWorldAverageEcoScore(world) > 50;
            case "eco_score_low"     -> getWorldAverageEcoScore(world) < 20;
            case "time_day"          -> world.getTime() < 12000;
            case "time_night"        -> world.getTime() >= 12000;
            case "debate_not_active" -> !plugin.getDebateManager().isDebateActive();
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
        log.fine("[RoutineManager] Registered routine: " + routine.getName());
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

    // ─── Director Status ──────────────────────────────────────────────────────

    /**
     * Returns the routines that are being performed right now.
     *
     * @return the running routines, without duplicates
     */
    public List<Routine> getRunningRoutines() {
        List<Routine> running = new ArrayList<>();
        for (NpcRoutineState state : npcStates.values()) {
            if (state.isDriver() && !running.contains(state.getCurrentRoutine())) {
                running.add(state.getCurrentRoutine());
            }
        }
        return running;
    }

    /**
     * Returns the step a running routine is on.
     *
     * @param routine the routine
     * @return the zero-based step index, or -1 if it is not running
     */
    public int getCurrentStep(Routine routine) {
        for (NpcRoutineState state : npcStates.values()) {
            if (state.isDriver() && state.getCurrentRoutine() == routine) return state.getStepIndex();
        }
        return -1;
    }

    /**
     * Returns how long a routine still has to cool down.
     *
     * @param routine the routine
     * @return the remaining cooldown in ticks; zero if it can run again
     */
    public long getCooldownRemaining(Routine routine) {
        Long last = lastRunTick.get(routine.getName());
        if (last == null) return 0;
        return Math.max(0, routine.getCooldownTicks() - (plugin.getServer().getCurrentTick() - last));
    }

    /**
     * Returns whether the director starts routines on its own.
     *
     * @return {@code true} if autonomous scheduling is on
     */
    public boolean isAutoEnabled() {
        return autoEnabled;
    }

    /**
     * Switches autonomous scheduling on or off until the next restart or reload.
     *
     * @param enabled whether the director should start routines on its own
     */
    public void setAutoEnabled(boolean enabled) {
        this.autoEnabled = enabled;
        if (enabled) {
            nextAutoTick = plugin.getServer().getCurrentTick() + DIRECTOR_RETRY_TICKS;
        }
    }

    /**
     * Returns how long until the director next looks for a routine to start.
     *
     * @return the wait in ticks; zero if it is ready now
     */
    public long getTicksUntilNextAuto() {
        return Math.max(0, nextAutoTick - plugin.getServer().getCurrentTick());
    }

    /**
     * Stops everything, then reads the {@code routines} section of {@code config.yml} and
     * {@code routines.yml} again.
     *
     * @return the number of routines loaded
     */
    public int reload() {
        stopAll();
        routineRegistry.clear();
        plugin.reloadConfig();
        loadSettings();
        new RoutineLoader(plugin, this, locationRegistry).loadAll();
        return routineRegistry.size();
    }

    // ─── Cleanup ──────────────────────────────────────────────────────────────

    /**
     * Stops the tick loop and ends every running routine. Called on plugin disable.
     */
    public void cancelAll() {
        tickTask.cancel();
        stopAll();
        mover.clear();
        World world = plugin.getDimensionManager().getVerdantWorld();
        if (world != null) releaseKeptChunks(world);
    }
}
