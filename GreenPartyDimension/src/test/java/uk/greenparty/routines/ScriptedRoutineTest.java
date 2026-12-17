package uk.greenparty.routines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import uk.greenparty.routines.steps.ActionStep;
import uk.greenparty.routines.steps.DutyStep;
import uk.greenparty.routines.steps.GroupSayStep;
import uk.greenparty.routines.steps.HoldStep;
import uk.greenparty.routines.steps.WaitStep;

/**
 * Tests for the parts of the unified engine that need no server: routines the plugin scripts
 * itself (duty, debates), the multi-pass step contract and the one rule for "busy".
 */
class ScriptedRoutineTest {

    @Test
    void routinesFromTheFileAreNeverAmbientAndHaveNoOwnerToNotify() {
        Routine loaded = new Routine("council_session", "A session", List.of("Councillor Wheatgrass"),
            3600, 12000, 5, 10, List.of(new WaitStep(20)));
        assertFalse(loaded.isAmbient());
        loaded.ended(true); // must not throw without a callback
    }

    @Test
    void scriptedRoutineCarriesItsFlagsAndTellsItsOwnerHowItEnded() {
        List<Boolean> endings = new ArrayList<>();
        Routine debate = Routine.scripted("council_debate", "MOTION 88c", List.of("A", "B"), 4000, 10,
            List.of(new WaitStep(20)), false, endings::add);
        assertFalse(debate.isAmbient());
        assertEquals(10, debate.getPriority());
        assertEquals(0, debate.getWeight(), "the director must never draw a scripted routine by weight");
        assertEquals(0, debate.getCooldownTicks());
        assertTrue(debate.getConditions().isEmpty());

        debate.ended(false);
        debate.ended(true);
        assertEquals(List.of(false, true), endings);
    }

    @Test
    void dutyIsAnAmbientOnePersonRoutine() {
        DutyStep step = new DutyStep(DutyRoster.Zone.TREE_FARM, 0.055);
        Routine duty = Routine.scripted("duty_tree_farm", "On duty at the Tree Farm",
            List.of("Junior Researcher Willow"), 2000, 0, List.of(step), true, null);
        assertTrue(duty.isAmbient());
        assertEquals(DutyRoster.Zone.TREE_FARM, step.getZone());
        assertFalse(step.isComplete(new NpcRoutineState()), "a duty lasts until the roster says otherwise");
        assertEquals(RoutineStep.StepType.DUTY, step.getType());
    }

    @Test
    void ordinaryStepsAreCompleteAfterOneGo() {
        assertTrue(new WaitStep(20).isComplete(new NpcRoutineState()));
        AtomicInteger runs = new AtomicInteger();
        ActionStep action = new ActionStep("count", driver -> runs.incrementAndGet(), 40);
        NpcRoutineState state = new NpcRoutineState();
        assertEquals(40, action.execute(null, state, null));
        assertEquals(1, runs.get());
        assertTrue(action.isComplete(state));
    }

    @Test
    void holdKeepsTheRoutineInPlaceUntilReleased() {
        AtomicBoolean open = new AtomicBoolean(false);
        HoldStep hold = new HoldStep("the vote opening", open::get);
        NpcRoutineState state = new NpcRoutineState();
        assertTrue(hold.execute(null, state, null) > 0);
        assertFalse(hold.isComplete(state));
        open.set(true);
        assertEquals(0, hold.execute(null, state, null));
        assertTrue(hold.isComplete(state));
    }

    @Test
    void groupSayUsesTheSameMultiPassContract() {
        GroupSayStep say = new GroupSayStep(List.of(
            new GroupSayStep.DialogueLine("A", "one"), new GroupSayStep.DialogueLine("B", "two")), 80);
        NpcRoutineState state = new NpcRoutineState();
        assertFalse(say.isComplete(state));
        state.setScratch("group_say_done", true);
        assertTrue(say.isComplete(state));
        say.reset(state);
        assertFalse(say.isComplete(state), "reset lets a later GROUP_SAY start from its first line");
    }

    @Test
    void idleAndOnDutyCouncillorsAreAlwaysAvailable() {
        assertFalse(RoutineScheduler.isBusy(true, false, 0, 5, true));
        assertFalse(RoutineScheduler.isBusy(true, false, 0, 5, false));
        // On duty: available to the director and to any triggered routine, whatever the numbers.
        assertFalse(RoutineScheduler.isBusy(false, true, 0, 5, true));
        assertFalse(RoutineScheduler.isBusy(false, true, 0, 0, false));
    }

    @Test
    void performersAreOffLimitsToTheDirectorAndToEqualOrLowerPriorities() {
        assertTrue(RoutineScheduler.isBusy(false, false, 5, 10, true), "the director never interrupts a show");
        assertTrue(RoutineScheduler.isBusy(false, false, 5, 5, false));
        assertTrue(RoutineScheduler.isBusy(false, false, 10, 5, false));
        assertFalse(RoutineScheduler.isBusy(false, false, 5, 10, false), "a debate may interrupt a council routine");
    }
}
