package uk.greenparty.routines.steps;

import java.util.function.BooleanSupplier;
import org.bukkit.entity.Entity;
import uk.greenparty.routines.NpcRoutineState;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.RoutineStep;

/**
 * HoldStep — keeps a routine where it is until something outside the script is true.
 *
 * <p>Like {@link ActionStep} this is only used by routines the plugin builds itself. The
 * council debate uses it to keep the councillors at their podiums until the announced
 * countdown has run out, however long the walk there took.</p>
 */
public class HoldStep implements RoutineStep {

    /** How often the condition is looked at. */
    private static final int CHECK_TICKS = 10;

    private final String description;
    private final BooleanSupplier released;

    /**
     * Creates the step.
     *
     * @param description what the routine is waiting for, for {@code /routine status}
     * @param released    returns {@code true} once the routine may carry on
     */
    public HoldStep(String description, BooleanSupplier released) {
        this.description = description;
        this.released = released;
    }

    @Override
    public StepType getType() {
        return StepType.HOLD;
    }

    @Override
    public int execute(Entity npc, NpcRoutineState state, RoutineManager manager) {
        return released.getAsBoolean() ? 0 : CHECK_TICKS;
    }

    @Override
    public boolean isComplete(NpcRoutineState state) {
        return released.getAsBoolean();
    }

    @Override
    public String describe() {
        return "Hold[" + description + "]";
    }
}
