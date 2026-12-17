package uk.co.xfour.spacetravel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Suppresses duplicate interactions that the server reports for a single right-click.
 *
 * <p>One click can produce several interact events (main hand, off hand, and a block click followed by an air
 * click). The throttle lets the first one through and rejects the rest that arrive within a few ticks.</p>
 */
public final class UseThrottle {
    private final int minIntervalTicks;
    private final Map<UUID, Integer> lastUseTick = new HashMap<>();

    /**
     * Creates a throttle.
     *
     * @param minIntervalTicks the minimum number of ticks between two accepted uses by the same player
     */
    public UseThrottle(int minIntervalTicks) {
        this.minIntervalTicks = Math.max(1, minIntervalTicks);
    }

    /**
     * Records a use attempt and reports whether it should be processed.
     *
     * @param playerId the acting player
     * @param currentTick the current server tick
     * @return {@code true} if the use is accepted, {@code false} if it duplicates a very recent one
     */
    public boolean tryAcquire(UUID playerId, int currentTick) {
        Integer last = lastUseTick.get(playerId);
        if (last != null) {
            int elapsed = currentTick - last;
            if (elapsed >= 0 && elapsed < minIntervalTicks) {
                return false;
            }
        }
        lastUseTick.put(playerId, currentTick);
        return true;
    }

    /**
     * Forgets a player, for example when they disconnect.
     *
     * @param playerId the player to forget
     */
    public void forget(UUID playerId) {
        lastUseTick.remove(playerId);
    }
}
