package uk.greenparty.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests for the pure calculations in {@link GreenCreditManager}.
 */
class ManagerMathTest {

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
