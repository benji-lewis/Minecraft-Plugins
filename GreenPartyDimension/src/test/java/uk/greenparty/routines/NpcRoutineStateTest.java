package uk.greenparty.routines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NpcRoutineState}.
 */
class NpcRoutineStateTest {

    private static Routine routine(int priority) {
        return new Routine("test", "a test routine", List.of("A", "B"), 100, 0, priority, 1, List.of());
    }

    @Test
    void newStateIsIdleAndNeitherDriverNorFollower() {
        NpcRoutineState state = new NpcRoutineState();
        assertTrue(state.isIdle());
        assertFalse(state.isDriver());
        assertFalse(state.isFollower());
    }

    @Test
    void startRoutineMakesTheNpcTheDriver() {
        NpcRoutineState state = new NpcRoutineState();
        state.startRoutine(routine(5));
        assertTrue(state.isDriver());
        assertFalse(state.isFollower());
        assertTrue(state.isLocked());
        assertEquals(5, state.getPriority());
    }

    @Test
    void followerIsBusyButNeverDrives() {
        Routine routine = routine(5);
        NpcRoutineState state = new NpcRoutineState();
        state.followRoutine(routine, 9);
        assertFalse(state.isIdle(), "a follower must not be available for other routines");
        assertTrue(state.isFollower());
        assertFalse(state.isDriver(), "only one NPC may execute the steps");
        assertEquals(9, state.getPriority(), "the override priority applies to followers too");
        assertEquals(routine, state.getCurrentRoutine());
    }

    @Test
    void interruptReleasesAFollowerCompletely() {
        NpcRoutineState state = new NpcRoutineState();
        state.followRoutine(routine(5), 5);
        state.setScratch("group_say_index", 3);
        state.interrupt();
        assertTrue(state.isIdle());
        assertFalse(state.isFollower());
        assertFalse(state.isLocked());
        assertNull(state.getCurrentRoutine());
        assertEquals(0, state.getScratchInt("group_say_index", 0));
    }

    @Test
    void restartingAsDriverClearsTheFollowerFlag() {
        NpcRoutineState state = new NpcRoutineState();
        state.followRoutine(routine(1), 1);
        state.startRoutine(routine(7));
        assertTrue(state.isDriver());
        assertEquals(7, state.getPriority());
    }

    @Test
    void advanceAndSkipMoveTheStepIndex() {
        NpcRoutineState state = new NpcRoutineState();
        state.startRoutine(routine(1));
        state.advanceStep(20);
        assertEquals(1, state.getStepIndex());
        assertTrue(state.isWaiting());
        state.skipSteps(2);
        assertEquals(3, state.getStepIndex());
        assertFalse(state.isWaiting());
    }
}
