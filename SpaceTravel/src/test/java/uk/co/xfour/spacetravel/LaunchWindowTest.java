package uk.co.xfour.spacetravel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests for launch window utilities.
 */
class LaunchWindowTest {
    @Test
    void normaliseWindowHoursClampsToSupportedRange() {
        assertEquals(1, LaunchWindow.normaliseWindowHours(-3));
        assertEquals(1, LaunchWindow.normaliseWindowHours(0));
        assertEquals(72, LaunchWindow.normaliseWindowHours(200));
        assertEquals(24, LaunchWindow.normaliseWindowHours(24));
    }

    @Test
    void remainingCooldownRoundsUpAndExpires() {
        assertEquals(45, LaunchWindow.remainingCooldownSeconds(0, 45));
        assertEquals(45, LaunchWindow.remainingCooldownSeconds(1, 45));
        assertEquals(1, LaunchWindow.remainingCooldownSeconds(44_500, 45));
        assertEquals(0, LaunchWindow.remainingCooldownSeconds(45_000, 45));
        assertEquals(0, LaunchWindow.remainingCooldownSeconds(90_000, 45));
    }

    @Test
    void remainingCooldownHandlesDisabledCooldownAndClockSkew() {
        assertEquals(0, LaunchWindow.remainingCooldownSeconds(0, 0));
        assertEquals(0, LaunchWindow.remainingCooldownSeconds(0, -10));
        assertEquals(10, LaunchWindow.remainingCooldownSeconds(-5_000, 10));
    }

    @Test
    void effectTicksClampsAndNeverOverflows() {
        assertEquals(6000, LaunchWindow.effectTicks(300));
        assertEquals(20, LaunchWindow.effectTicks(0));
        assertEquals(20, LaunchWindow.effectTicks(-1));
        assertEquals(LaunchWindow.MAX_EFFECT_SECONDS * 20, LaunchWindow.effectTicks(Integer.MAX_VALUE));
    }

    @Test
    void dockAltitudeStaysInsideWorld() {
        assertEquals(200, LaunchWindow.dockAltitude(64, -64, 320));
        assertEquals(250, LaunchWindow.dockAltitude(250, -64, 320));
        assertEquals(316, LaunchWindow.dockAltitude(319, -64, 320));
        assertEquals(200, LaunchWindow.dockAltitude(64, 0, 256));
        assertEquals(124, LaunchWindow.dockAltitude(64, 0, 128));
    }
}
