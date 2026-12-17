package uk.greenparty.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests for the pure calculations in {@link NPCScheduleManager} and {@link GreenCreditManager}.
 */
class ManagerMathTest {

    @Test
    void scheduleSlotAdvancesEveryTwoThousandTicks() {
        assertEquals(0, NPCScheduleManager.hourSlot(0));
        assertEquals(0, NPCScheduleManager.hourSlot(1999));
        assertEquals(1, NPCScheduleManager.hourSlot(2000));
        assertEquals(11, NPCScheduleManager.hourSlot(23999));
    }

    @Test
    void scheduleSlotWrapsAndKeepsMovingOnLongRunningWorlds() {
        // The dimension freezes its time of day at noon; slots must still change as
        // absolute game time passes, including far beyond a single day.
        assertEquals(0, NPCScheduleManager.hourSlot(24000));
        long late = 10_000_000_000L;
        assertNotEquals(NPCScheduleManager.hourSlot(late), NPCScheduleManager.hourSlot(late + 2000));
        assertEquals(11, NPCScheduleManager.hourSlot(-1), "negative times must not yield a negative slot");
    }

    @Test
    void seasonalMultiplierBoostsCredits() {
        assertEquals(15, GreenCreditManager.applyMultiplier(10, 1.5));
        assertEquals(2, GreenCreditManager.applyMultiplier(1, 1.5), "1.5 rounds half up");
        assertEquals(20, GreenCreditManager.applyMultiplier(10, 2.0));
    }

    @Test
    void multiplierNeverReducesOrCorruptsAnAward() {
        assertEquals(10, GreenCreditManager.applyMultiplier(10, 1.0));
        assertEquals(10, GreenCreditManager.applyMultiplier(10, 0.5));
        assertEquals(10, GreenCreditManager.applyMultiplier(10, Double.NaN));
        assertEquals(10, GreenCreditManager.applyMultiplier(10, Double.POSITIVE_INFINITY));
        assertEquals(0, GreenCreditManager.applyMultiplier(0, 3.0));
        assertEquals(Integer.MAX_VALUE, GreenCreditManager.applyMultiplier(Integer.MAX_VALUE, 2.0));
    }
}
