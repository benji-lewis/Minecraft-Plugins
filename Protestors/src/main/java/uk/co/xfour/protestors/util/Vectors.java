package uk.co.xfour.protestors.util;

import java.util.Random;
import org.bukkit.util.Vector;

/**
 * Vector helpers that never produce non-finite components.
 */
public final class Vectors {
    private static final double MIN_LENGTH_SQUARED = 1.0E-6;

    private Vectors() {
    }

    /**
     * Computes the horizontal unit direction pointing away from a threat.
     *
     * <p>When both positions share the same column the direction is undefined, so a random
     * horizontal direction is returned instead of a {@code NaN} vector.</p>
     *
     * @param from the position of the fleeing entity
     * @param threat the position to flee from
     * @param random the random source used when the positions overlap
     * @return a unit vector with a zero vertical component
     */
    public static Vector horizontalAwayFrom(Vector from, Vector threat, Random random) {
        Vector direction = new Vector(from.getX() - threat.getX(), 0.0, from.getZ() - threat.getZ());
        if (direction.lengthSquared() < MIN_LENGTH_SQUARED) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            return new Vector(Math.cos(angle), 0.0, Math.sin(angle));
        }
        return direction.normalize();
    }

    /**
     * Picks a random horizontal offset whose distance lies between two bounds.
     *
     * @param random the random source
     * @param minDistance the smallest distance from the origin
     * @param maxDistance the largest distance from the origin
     * @return an offset with a zero vertical component
     */
    public static Vector randomHorizontalOffset(Random random, double minDistance, double maxDistance) {
        double angle = random.nextDouble() * Math.PI * 2.0;
        double distance = minDistance + random.nextDouble() * Math.max(0.0, maxDistance - minDistance);
        return new Vector(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
    }
}
