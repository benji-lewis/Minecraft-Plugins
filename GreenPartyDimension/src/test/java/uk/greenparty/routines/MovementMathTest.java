package uk.greenparty.routines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link MovementMath}.
 */
class MovementMathTest {

    @Test
    void horizontalDistanceIgnoresHeight() {
        assertEquals(5.0, MovementMath.horizontalDistance(0, 0, 3, 4), 1e-9);
    }

    @Test
    void stepMovesExactlySpeedTowardsTarget() {
        double[] next = MovementMath.stepTowards(0, 0, 10, 0, 0.22);
        assertEquals(0.22, next[0], 1e-9);
        assertEquals(0.0, next[1], 1e-9);
    }

    @Test
    void stepNeverOvershootsTarget() {
        double[] next = MovementMath.stepTowards(9.9, 4.0, 10, 4, 0.22);
        assertEquals(10.0, next[0], 1e-9);
        assertEquals(4.0, next[1], 1e-9);
    }

    @Test
    void stepOnTopOfTargetProducesNoNaN() {
        double[] next = MovementMath.stepTowards(3.5, -7.25, 3.5, -7.25, 0.22);
        assertEquals(3.5, next[0], 0.0);
        assertEquals(-7.25, next[1], 0.0);
        assertFalse(Double.isNaN(next[0]) || Double.isNaN(next[1]));
    }

    @Test
    void repeatedStepsArriveInExpectedNumberOfTicks() {
        double x = -3;
        double z = 2;
        int ticks = 0;
        while (MovementMath.horizontalDistance(x, z, 5, 8) > 1e-9 && ticks < 1000) {
            double[] next = MovementMath.stepTowards(x, z, 5, 8, 0.22);
            x = next[0];
            z = next[1];
            ticks++;
        }
        // distance 10 at 0.22 blocks per tick
        assertEquals(46, ticks);
    }

    @Test
    void yawFollowsMinecraftConvention() {
        assertEquals(0f, MovementMath.yawTowards(0, 0, 0, 5), 1e-4f, "south is yaw 0");
        assertEquals(-90f, MovementMath.yawTowards(0, 0, 5, 0), 1e-4f, "east is yaw -90");
        assertEquals(90f, MovementMath.yawTowards(0, 0, -5, 0), 1e-4f, "west is yaw 90");
    }

    @Test
    void routineThatNeverRanIsNotOnCooldown() {
        // Regression: a missing entry used to be treated as "ran at tick 0", which put
        // every routine on cooldown for the first cooldown period after server start.
        assertFalse(MovementMath.isOnCooldown(null, 100, 18000));
    }

    @Test
    void cooldownExpiresAfterConfiguredTicks() {
        assertTrue(MovementMath.isOnCooldown(1000L, 1000 + 17999, 18000));
        assertFalse(MovementMath.isOnCooldown(1000L, 1000 + 18000, 18000));
        assertFalse(MovementMath.isOnCooldown(1000L, 1001, 0));
    }
}
