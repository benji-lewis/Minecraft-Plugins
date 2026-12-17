package uk.greenparty.routines.steps;

import java.util.function.Consumer;
import org.bukkit.entity.Entity;
import uk.greenparty.routines.NpcRoutineState;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.RoutineStep;

/**
 * ActionStep — runs a piece of plugin code as one step of a routine.
 *
 * <p>This step cannot be written in {@code routines.yml}. It exists for routines that the
 * plugin builds itself, such as the player-voted council debate, whose script has to call
 * back into game logic (open the vote, speak a line, announce the winner) at exact points of
 * the performance.</p>
 */
public class ActionStep implements RoutineStep {

    private final String description;
    private final Consumer<Entity> action;
    private final int pauseTicks;

    /**
     * Creates the step.
     *
     * @param description what the step does, for {@code /routine status} and the log
     * @param action      the code to run; it receives the routine's driver
     * @param pauseTicks  how long the routine waits afterwards
     */
    public ActionStep(String description, Consumer<Entity> action, int pauseTicks) {
        this.description = description;
        this.action = action;
        this.pauseTicks = Math.max(0, pauseTicks);
    }

    @Override
    public StepType getType() {
        return StepType.ACTION;
    }

    @Override
    public int execute(Entity npc, NpcRoutineState state, RoutineManager manager) {
        action.accept(npc);
        return pauseTicks;
    }

    @Override
    public String describe() {
        return "Action[" + description + "]";
    }
}
