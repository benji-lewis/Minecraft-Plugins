package uk.co.xfour.protestors.util;

import java.util.Random;

/**
 * Helpers for probability checks driven by configuration values.
 */
public final class Chance {
    private Chance() {
    }

    /**
     * Restricts a configured probability to the range {@code 0.0} to {@code 1.0}.
     *
     * @param chance the configured probability
     * @return the probability, clamped; {@code NaN} is treated as {@code 0.0}
     */
    public static double clamp(double chance) {
        if (Double.isNaN(chance)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, chance));
    }

    /**
     * Rolls against a probability.
     *
     * @param random the random source
     * @param chance the probability of success; values outside {@code 0.0} to {@code 1.0} are clamped
     * @return {@code true} on success; a chance of {@code 0.0} never succeeds and {@code 1.0} always does
     */
    public static boolean roll(Random random, double chance) {
        return random.nextDouble() < clamp(chance);
    }
}
