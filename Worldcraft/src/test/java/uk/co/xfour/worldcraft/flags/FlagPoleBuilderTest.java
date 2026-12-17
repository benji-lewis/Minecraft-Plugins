package uk.co.xfour.worldcraft.flags;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for flag pole sizing rules.
 */
class FlagPoleBuilderTest {
    @Test
    void poleHeightIsClampedToSupportedRange() {
        assertEquals(3, FlagPoleBuilder.clampPoleHeight(3));
        assertEquals(FlagPoleBuilder.MIN_POLE_HEIGHT, FlagPoleBuilder.clampPoleHeight(0));
        assertEquals(FlagPoleBuilder.MIN_POLE_HEIGHT, FlagPoleBuilder.clampPoleHeight(-50));
        assertEquals(FlagPoleBuilder.MAX_POLE_HEIGHT, FlagPoleBuilder.clampPoleHeight(100000));
    }

    @Test
    void poleAndFlagMustFitInsideBuildHeight() {
        assertTrue(FlagPoleBuilder.fitsWorldHeight(64, 3, -64, 320));
        // Pole at 316..318 with the flag at 319, the highest buildable block.
        assertTrue(FlagPoleBuilder.fitsWorldHeight(316, 3, -64, 320));
        assertFalse(FlagPoleBuilder.fitsWorldHeight(317, 3, -64, 320));
        assertTrue(FlagPoleBuilder.fitsWorldHeight(-64, 3, -64, 320));
        assertFalse(FlagPoleBuilder.fitsWorldHeight(-65, 3, -64, 320));
        assertFalse(FlagPoleBuilder.fitsWorldHeight(Integer.MAX_VALUE, 3, -64, 320));
    }
}
