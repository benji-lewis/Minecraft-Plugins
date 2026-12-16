package uk.co.xfour.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for transport tuning helpers.
 */
class TransportTuningTest {
    private static final double EPSILON = 1.0e-9;

    @Test
    void clampSpeedWithinBounds() {
        assertEquals(0.1, TransportTuning.clampSpeed(-4.0));
        assertEquals(5.0, TransportTuning.clampSpeed(9.9));
        assertEquals(1.5, TransportTuning.clampSpeed(1.5));
    }

    @Test
    void clampSpeedRejectsNonFiniteValues() {
        assertEquals(0.1, TransportTuning.clampSpeed(Double.NaN));
        assertEquals(5.0, TransportTuning.clampSpeed(Double.POSITIVE_INFINITY));
        assertEquals(0.1, TransportTuning.clampSpeed(Double.NEGATIVE_INFINITY));
    }

    @Test
    void clampRunwayLengthBoundsTheScan() {
        assertEquals(0, TransportTuning.clampRunwayLength(-5));
        assertEquals(64, TransportTuning.clampRunwayLength(64));
        assertEquals(TransportTuning.MAX_RUNWAY_LENGTH, TransportTuning.clampRunwayLength(1_000_000));
    }

    @Test
    void horizontalDirectionMatchesMinecraftYaw() {
        assertDirection(0.0, 1.0, TransportTuning.horizontalDirection(0f));
        assertDirection(-1.0, 0.0, TransportTuning.horizontalDirection(90f));
        assertDirection(0.0, -1.0, TransportTuning.horizontalDirection(180f));
        assertDirection(1.0, 0.0, TransportTuning.horizontalDirection(-90f));
    }

    @Test
    void horizontalDirectionIsAlwaysAFiniteUnitVector() {
        for (float yaw = -720f; yaw <= 720f; yaw += 7.5f) {
            double[] direction = TransportTuning.horizontalDirection(yaw);
            assertTrue(Double.isFinite(direction[0]) && Double.isFinite(direction[1]));
            assertEquals(1.0, Math.hypot(direction[0], direction[1]), EPSILON);
        }
    }

    @Test
    void verticalVelocityFollowsPitch() {
        assertEquals(0.0, TransportTuning.verticalVelocity(0f, 0.2, 80, 120, false), EPSILON);
        assertEquals(0.1, TransportTuning.verticalVelocity(-90f, 0.2, 80, 120, false), EPSILON);
        assertEquals(-0.1, TransportTuning.verticalVelocity(90f, 0.2, 80, 120, false), EPSILON);
    }

    @Test
    void verticalVelocityTreatsTargetAsCeilingWithoutAutoClimb() {
        assertEquals(0.0, TransportTuning.verticalVelocity(-90f, 0.2, 120, 120, false), EPSILON);
        assertEquals(0.0, TransportTuning.verticalVelocity(-45f, 0.2, 150, 120, false), EPSILON);
        assertEquals(-0.1, TransportTuning.verticalVelocity(90f, 0.2, 150, 120, false), EPSILON);
    }

    @Test
    void verticalVelocityAutoClimbIsBounded() {
        assertEquals(0.4, TransportTuning.verticalVelocity(0f, 0.3, 64, 240, true), EPSILON);
        assertEquals(-0.4, TransportTuning.verticalVelocity(0f, 0.3, 400, 240, true), EPSILON);
        assertEquals(0.1, TransportTuning.verticalVelocity(0f, 0.3, 235, 240, true), EPSILON);
        assertEquals(0.0, TransportTuning.verticalVelocity(0f, 0.3, Double.NaN, 240, true), EPSILON);
    }

    @Test
    void burnFuelOnlyWhenTheCarMoved() {
        assertEquals(100, TransportTuning.burnFuel(100, 0.0));
        assertEquals(100, TransportTuning.burnFuel(100, 0.2));
        assertEquals(99, TransportTuning.burnFuel(100, 0.25));
        assertEquals(99, TransportTuning.burnFuel(100, 400.0));
        assertEquals(0, TransportTuning.burnFuel(1, 4.0));
        assertEquals(0, TransportTuning.burnFuel(0, 4.0));
        assertEquals(0, TransportTuning.burnFuel(-3, 0.0));
        assertEquals(50, TransportTuning.burnFuel(50, Double.NaN));
    }

    @Test
    void spaceshipAltitudeRespectsDimensionCeilings() {
        assertEquals(240.0, TransportTuning.spaceshipAltitude(-64, 320, 384));
        assertEquals(112.0, TransportTuning.spaceshipAltitude(0, 256, 128));
        assertEquals(240.0, TransportTuning.spaceshipAltitude(0, 256, 256));
    }

    @Test
    void dockAltitudeStaysInsideWorld() {
        assertEquals(200, TransportTuning.dockAltitude(64, -64, 320));
        assertEquals(250, TransportTuning.dockAltitude(250, -64, 320));
        assertEquals(316, TransportTuning.dockAltitude(319, -64, 320));
        assertEquals(124, TransportTuning.dockAltitude(64, 0, 128));
    }

    private static void assertDirection(double expectedX, double expectedZ, double[] actual) {
        assertEquals(expectedX, actual[0], EPSILON);
        assertEquals(expectedZ, actual[1], EPSILON);
    }
}
