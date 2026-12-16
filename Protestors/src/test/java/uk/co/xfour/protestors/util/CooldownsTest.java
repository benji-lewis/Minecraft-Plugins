package uk.co.xfour.protestors.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CooldownsTest {
    private final Cooldowns cooldowns = new Cooldowns();
    private final UUID player = UUID.randomUUID();

    @Test
    void secondUseInsideCooldownIsRejected() {
        assertTrue(cooldowns.tryUse(player, 1_000L, 5_000L));
        assertFalse(cooldowns.tryUse(player, 5_999L, 5_000L));
        assertEquals(1L, cooldowns.remainingMillis(player, 5_999L));
    }

    @Test
    void useIsAllowedAgainOnceCooldownExpires() {
        assertTrue(cooldowns.tryUse(player, 1_000L, 5_000L));
        assertTrue(cooldowns.tryUse(player, 6_000L, 5_000L));
    }

    @Test
    void cooldownsArePerPlayer() {
        assertTrue(cooldowns.tryUse(player, 0L, 5_000L));
        assertTrue(cooldowns.tryUse(UUID.randomUUID(), 0L, 5_000L));
    }

    @Test
    void zeroCooldownNeverBlocks() {
        assertTrue(cooldowns.tryUse(player, 0L, 0L));
        assertTrue(cooldowns.tryUse(player, 0L, 0L));
    }

    @Test
    void clearMakesPlayerReadyImmediately() {
        cooldowns.tryUse(player, 0L, 5_000L);
        cooldowns.clear(player);
        assertEquals(0L, cooldowns.remainingMillis(player, 1L));
    }
}
