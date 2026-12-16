package uk.co.xfour.protestors.util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tracks per-player cooldowns against a caller-supplied clock.
 */
public final class Cooldowns {
    private final Map<UUID, Long> readyAt = new HashMap<>();

    /**
     * Starts a cooldown for a player if they are not already on one.
     *
     * @param playerId the player to check
     * @param nowMillis the current time in milliseconds
     * @param cooldownMillis the cooldown length in milliseconds; zero or less disables the cooldown
     * @return {@code true} when the player was ready and the cooldown has now started
     */
    public boolean tryUse(UUID playerId, long nowMillis, long cooldownMillis) {
        if (remainingMillis(playerId, nowMillis) > 0) {
            return false;
        }
        if (cooldownMillis > 0) {
            readyAt.put(playerId, nowMillis + cooldownMillis);
        } else {
            readyAt.remove(playerId);
        }
        return true;
    }

    /**
     * Returns how long a player still has to wait.
     *
     * @param playerId the player to check
     * @param nowMillis the current time in milliseconds
     * @return the remaining cooldown in milliseconds, or zero when the player is ready
     */
    public long remainingMillis(UUID playerId, long nowMillis) {
        Long ready = readyAt.get(playerId);
        return ready == null ? 0L : Math.max(0L, ready - nowMillis);
    }

    /**
     * Forgets a player's cooldown.
     *
     * @param playerId the player to forget
     */
    public void clear(UUID playerId) {
        readyAt.remove(playerId);
    }

    /**
     * Forgets every cooldown.
     */
    public void clearAll() {
        readyAt.clear();
    }
}
