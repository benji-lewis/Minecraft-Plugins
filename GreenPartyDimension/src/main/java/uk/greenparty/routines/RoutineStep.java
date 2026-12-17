package uk.greenparty.routines;

import org.bukkit.entity.Entity;

/**
 * RoutineStep — A single discrete action in a scripted routine.
 *
 * Each step is executed by the RoutineManager and returns a result indicating
 * whether execution should continue immediately or pause for a duration.
 *
 * Implementing a new step type:
 *   1. Add a new StepType enum entry
 *   2. Create a class implementing RoutineStep
 *   3. Register it in RoutineLoader.buildStep()
 *
 * Design principle: steps are immutable data objects. All state lives in NpcRoutineState.
 */
public interface RoutineStep {

    /**
     * The type of step — used for logging, serialisation, and routing in RoutineLoader.
     */
    StepType getType();

    /**
     * Execute this step for the given NPC.
     *
     * @param npc     The villager entity executing the step
     * @param state   The NPC's current routine state (for reading/writing transient data)
     * @param manager The RoutineManager (for spawning effects, sending messages, etc.)
     * @return Ticks to wait before advancing to the next step.
     *         Return 0 to advance immediately (synchronous steps like TurnFace).
     *         Return a positive number to pause (e.g., Wait(100) returns 100).
     */
    int execute(Entity npc, NpcRoutineState state, RoutineManager manager);

    /**
     * Human-readable description for logging and /routine info output.
     */
    String describe();

    /**
     * Tells the engine whether this step is finished after an {@link #execute} call.
     *
     * <p>Most steps do their work in one go and are always complete. A step that works in
     * several goes (a conversation spoken line by line, a councillor on duty, a hold) returns
     * {@code false}; the engine then waits for the returned pause and executes the same step
     * again instead of moving on.</p>
     *
     * @param state the routine state the step was executed with
     * @return {@code true} if the routine should advance to the next step
     */
    default boolean isComplete(NpcRoutineState state) {
        return true;
    }

    /**
     * Clears whatever this step keeps in the routine state. Called once when the step has
     * completed, so a later step of the same kind starts afresh.
     *
     * @param state the routine state the step was executed with
     */
    default void reset(NpcRoutineState state) {
    }

    // ─── Step Type Enum ───────────────────────────────────────────────────────

    enum StepType {
        MOVE_TO,       // Walk or teleport an NPC to a named location or coordinate
        SIT,           // Put the NPC in a crouching/sitting pose for a duration
        STAND,         // Cancel sitting / restore upright pose
        SAY,           // The NPC says something (chat message with name prefix)
        GROUP_SAY,     // Turn-based multi-NPC conversation
        WAIT,          // Pause N ticks before proceeding
        ANIMATE,       // Trigger an arm-swing or gesture animation
        TURN_FACE,     // Rotate NPC to face a named location or coordinate
        EMOTE,         // Particle effect + sound (celebration, distress, thinking, etc.)
        BROADCAST,     // Server-wide or world chat message
        CONDITIONAL,   // Skip next N steps if a named condition is false
        CHAIN_ROUTINE, // Queue another named routine after this one (for chaining/nesting)
        DUTY,          // (code only) A councillor's ordinary day at a rostered building
        ACTION,        // (code only) Run plugin code, e.g. open a debate's vote
        HOLD,          // (code only) Wait until something outside the script is true
    }
}
