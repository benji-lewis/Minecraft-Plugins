package uk.greenparty.routines;

import java.util.List;
import java.util.function.Consumer;

/**
 * Routine — A named, reusable scripted sequence for one or more NPCs.
 *
 * Routines are loaded from routines.yml at startup and can be triggered
 * by command, schedule, or event. They are immutable once loaded.
 *
 * YAML structure:
 * <pre>
 *   routines:
 *     council_session:
 *       name: "council_session"
 *       description: "Councillors convene in the chamber for a formal session"
 *       required_npcs:
 *         - "Councillor Wheatgrass"
 *         - "Recycling Evangelist Bramble"
 *       duration_ticks: 3600    # ~3 minutes
 *       cooldown_ticks: 12000   # 10 minutes between repeats
 *       priority: 5             # overrides normal schedule (prio 0)
 *       weight: 10              # relative weight for random scheduling
 *       conditions:             # optional: all must hold for the routine to start
 *         - "players_online"
 *       steps:
 *         - type: MOVE_TO
 *           npc: "Councillor Wheatgrass"
 *           location: "council_chamber"
 *           speed: WALK
 *         - ...
 * </pre>
 */
public class Routine {

    /** Internal identifier (snake_case). Used in commands: /routine trigger council_session */
    private final String name;

    /** Human-friendly description shown in /routine list */
    private final String description;

    /**
     * NPC names (stripped of colour) that must be present for this routine to run.
     * RoutineManager checks these are alive in the world before starting.
     */
    private final List<String> requiredNpcs;

    /**
     * Expected total duration in ticks. Used for scheduling and overlap detection.
     * Actual runtime may differ if steps finish early.
     */
    private final int durationTicks;

    /**
     * Minimum ticks between successive runs of this routine.
     * RoutineManager tracks last-run timestamp per routine name.
     */
    private final int cooldownTicks;

    /**
     * Priority level. Higher value = more important.
     *   0  — Normal (background schedule)
     *   5  — Council routine (overrides normal schedule)
     *   10 — Debate / event (overrides council routine)
     *   20 — Emergency (overrides everything)
     */
    private final int priority;

    /**
     * Relative weight for random scheduling. Higher = more likely to be picked
     * when the RoutineManager's idle scheduler chooses a random routine.
     * 0 = never auto-scheduled (manual/event trigger only).
     */
    private final int weight;

    /** The ordered list of steps that make up this routine. */
    private final List<RoutineStep> steps;

    /**
     * Condition names (see {@link RoutineConditions}) that must all hold for the routine to
     * start, whether the director picks it or it is triggered or chained.
     */
    private final List<String> conditions;

    /**
     * Whether this is background activity (a councillor on duty) rather than a performance.
     * Ambient routines never block a performance, are exempt from the watchdog and are not
     * listed as running shows.
     */
    private final boolean ambient;

    /** Called once when the routine ends; receives whether it ran to its last step. */
    private final Consumer<Boolean> onEnd;

    // ─── Constructor ──────────────────────────────────────────────────────────

    /**
     * Creates a routine without start conditions.
     *
     * @param name          the routine identifier
     * @param description   the human-friendly description
     * @param requiredNpcs  colour-stripped names of the councillors taking part
     * @param durationTicks the expected duration
     * @param cooldownTicks the minimum gap between runs
     * @param priority      the priority level
     * @param weight        the auto-scheduling weight; zero means never auto-scheduled
     * @param steps         the ordered steps
     */
    public Routine(String name, String description, List<String> requiredNpcs,
                   int durationTicks, int cooldownTicks, int priority, int weight,
                   List<RoutineStep> steps) {
        this(name, description, requiredNpcs, durationTicks, cooldownTicks, priority, weight, steps, List.of());
    }

    /**
     * Creates a routine.
     *
     * @param name          the routine identifier
     * @param description   the human-friendly description
     * @param requiredNpcs  colour-stripped names of the councillors taking part
     * @param durationTicks the expected duration
     * @param cooldownTicks the minimum gap between runs
     * @param priority      the priority level
     * @param weight        the auto-scheduling weight; zero means never auto-scheduled
     * @param steps         the ordered steps
     * @param conditions    condition names that must all hold for the routine to start
     */
    public Routine(String name, String description, List<String> requiredNpcs,
                   int durationTicks, int cooldownTicks, int priority, int weight,
                   List<RoutineStep> steps, List<String> conditions) {
        this(name, description, requiredNpcs, durationTicks, cooldownTicks, priority, weight, steps, conditions,
            false, null);
    }

    private Routine(String name, String description, List<String> requiredNpcs,
                    int durationTicks, int cooldownTicks, int priority, int weight,
                    List<RoutineStep> steps, List<String> conditions, boolean ambient, Consumer<Boolean> onEnd) {
        this.ambient = ambient;
        this.onEnd = onEnd;
        this.conditions = List.copyOf(conditions);
        this.name = name;
        this.description = description;
        this.requiredNpcs = List.copyOf(requiredNpcs);
        this.durationTicks = durationTicks;
        this.cooldownTicks = cooldownTicks;
        this.priority = priority;
        this.weight = weight;
        this.steps = List.copyOf(steps);
    }

    /**
     * Creates a routine that the plugin scripts itself instead of loading it from
     * {@code routines.yml}: a councillor's duty or a player-voted debate. Such a routine is
     * handed to {@link RoutineManager#startScripted}; it has no cooldown, no weight and no
     * start conditions because its owner decides when it runs.
     *
     * @param name          the name shown by {@code /routine status} and {@code /npc info}
     * @param description   what the councillors are doing
     * @param requiredNpcs  colour-stripped names of the councillors taking part; the first
     *                      one that is loaded drives the script
     * @param durationTicks the expected duration, for the overrun watchdog
     * @param priority      the priority level
     * @param steps         the ordered steps
     * @param ambient       {@code true} for background activity that any performance may
     *                      interrupt
     * @param onEnd         called once when the routine ends, with {@code true} if it ran to
     *                      its last step and {@code false} if it was stopped; may be
     *                      {@code null}
     * @return the routine
     */
    public static Routine scripted(String name, String description, List<String> requiredNpcs,
                                   int durationTicks, int priority, List<RoutineStep> steps,
                                   boolean ambient, Consumer<Boolean> onEnd) {
        return new Routine(name, description, requiredNpcs, durationTicks, 0, priority, 0, steps, List.of(),
            ambient, onEnd);
    }

    /**
     * Returns whether this is background activity rather than a performance.
     *
     * @return {@code true} for a duty routine
     */
    public boolean isAmbient() {
        return ambient;
    }

    /**
     * Tells the routine's owner that it has ended. Called by the routine engine only.
     *
     * @param completed whether the routine ran to its last step
     */
    void ended(boolean completed) {
        if (onEnd != null) onEnd.accept(completed);
    }

    // ─── Accessors ────────────────────────────────────────────────────────────

    public String getName()                { return name; }
    public String getDescription()         { return description; }
    public List<String> getRequiredNpcs()  { return requiredNpcs; }
    public int getDurationTicks()          { return durationTicks; }
    public int getCooldownTicks()          { return cooldownTicks; }
    public int getPriority()               { return priority; }
    public int getWeight()                 { return weight; }
    public List<RoutineStep> getSteps()    { return steps; }

    /**
     * Returns the conditions that must all hold for the routine to start.
     *
     * @return the condition names; empty if the routine can always start
     */
    public List<String> getConditions()    { return conditions; }

    @Override
    public String toString() {
        return String.format("Routine{name='%s', npcs=%s, steps=%d, prio=%d}",
            name, requiredNpcs, steps.size(), priority);
    }
}
