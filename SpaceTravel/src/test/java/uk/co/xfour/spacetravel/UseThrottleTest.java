package uk.co.xfour.spacetravel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Tests for the duplicate interaction throttle.
 */
class UseThrottleTest {
    @Test
    void rejectsDuplicateEventsFromTheSameClick() {
        UseThrottle throttle = new UseThrottle(2);
        UUID player = UUID.randomUUID();
        assertTrue(throttle.tryAcquire(player, 100));
        assertFalse(throttle.tryAcquire(player, 100));
        assertFalse(throttle.tryAcquire(player, 101));
        assertTrue(throttle.tryAcquire(player, 102));
    }

    @Test
    void rejectedAttemptsDoNotExtendTheWindow() {
        UseThrottle throttle = new UseThrottle(2);
        UUID player = UUID.randomUUID();
        assertTrue(throttle.tryAcquire(player, 10));
        assertFalse(throttle.tryAcquire(player, 11));
        assertTrue(throttle.tryAcquire(player, 12));
    }

    @Test
    void tracksPlayersIndependentlyAndForgetsThem() {
        UseThrottle throttle = new UseThrottle(2);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertTrue(throttle.tryAcquire(first, 5));
        assertTrue(throttle.tryAcquire(second, 5));
        throttle.forget(first);
        assertTrue(throttle.tryAcquire(first, 5));
        assertFalse(throttle.tryAcquire(second, 5));
    }

    @Test
    void acceptsUseAfterTickCounterRestarts() {
        UseThrottle throttle = new UseThrottle(2);
        UUID player = UUID.randomUUID();
        assertTrue(throttle.tryAcquire(player, 5000));
        assertTrue(throttle.tryAcquire(player, 3));
    }
}
