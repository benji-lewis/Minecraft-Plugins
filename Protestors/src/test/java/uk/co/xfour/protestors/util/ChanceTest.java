package uk.co.xfour.protestors.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class ChanceTest {
    @Test
    void clampKeepsProbabilitiesInRange() {
        assertEquals(0.0, Chance.clamp(-0.5));
        assertEquals(1.0, Chance.clamp(7.0));
        assertEquals(0.35, Chance.clamp(0.35));
        assertEquals(0.0, Chance.clamp(Double.NaN));
    }

    @Test
    void zeroChanceNeverSucceedsAndCertainChanceAlwaysDoes() {
        Random random = new Random(42L);
        for (int i = 0; i < 10_000; i++) {
            assertFalse(Chance.roll(random, 0.0));
            assertTrue(Chance.roll(random, 1.0));
        }
    }

    @Test
    void rollSucceedsAtRoughlyTheConfiguredRate() {
        Random random = new Random(7L);
        int successes = 0;
        for (int i = 0; i < 100_000; i++) {
            if (Chance.roll(random, 0.3)) {
                successes++;
            }
        }
        assertEquals(0.3, successes / 100_000.0, 0.01);
    }
}
