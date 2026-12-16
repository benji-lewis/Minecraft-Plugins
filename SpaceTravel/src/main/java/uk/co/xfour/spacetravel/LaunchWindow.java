package uk.co.xfour.spacetravel;

/**
 * Utility helpers for space travel timings.
 */
public final class LaunchWindow {
    /** Longest potion effect the plugin will apply, in seconds (one day). */
    public static final int MAX_EFFECT_SECONDS = 86_400;

    private static final int TICKS_PER_SECOND = 20;

    private LaunchWindow() {
    }

    /**
     * Normalises the window size for travel routes.
     *
     * @param hours the configured window size in hours
     * @return the normalised window size between 1 and 72
     */
    public static int normaliseWindowHours(int hours) {
        if (hours < 1) {
            return 1;
        }
        if (hours > 72) {
            return 72;
        }
        return hours;
    }

    /**
     * Calculates how many whole seconds of a cooldown are still outstanding.
     *
     * @param elapsedMillis the time since the cooldown started, in milliseconds
     * @param cooldownSeconds the configured cooldown length in seconds
     * @return the remaining seconds rounded up, or 0 when the cooldown has expired or is not positive
     */
    public static long remainingCooldownSeconds(long elapsedMillis, int cooldownSeconds) {
        if (cooldownSeconds <= 0) {
            return 0;
        }
        long remainingMillis = cooldownSeconds * 1000L - Math.max(0L, elapsedMillis);
        if (remainingMillis <= 0) {
            return 0;
        }
        return (remainingMillis + 999L) / 1000L;
    }

    /**
     * Converts a configured duration in seconds into a safe potion effect duration in ticks.
     *
     * @param seconds the configured duration in seconds
     * @return the duration in ticks, clamped between one second and {@link #MAX_EFFECT_SECONDS}
     */
    public static int effectTicks(int seconds) {
        int clamped = Math.max(1, Math.min(MAX_EFFECT_SECONDS, seconds));
        return clamped * TICKS_PER_SECOND;
    }

    /**
     * Chooses the altitude for orbital docks so the platform always fits inside the world.
     *
     * @param spawnY the Y coordinate of the world spawn
     * @param minHeight the lowest buildable Y coordinate of the world
     * @param maxHeight the exclusive upper build limit of the world
     * @return the platform Y coordinate, at least 200 where the world allows it and always leaving room to stand
     */
    public static int dockAltitude(int spawnY, int minHeight, int maxHeight) {
        int desired = Math.max(spawnY, 200);
        int ceiling = maxHeight - 4;
        return Math.max(minHeight, Math.min(desired, ceiling));
    }
}
