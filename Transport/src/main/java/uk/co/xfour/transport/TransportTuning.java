package uk.co.xfour.transport;

/**
 * Utility helpers for transport configuration values and vehicle physics.
 */
public final class TransportTuning {
    /** Longest runway, in blocks, that will be scanned when a plane is deployed. */
    public static final int MAX_RUNWAY_LENGTH = 256;
    /** Squared distance a car must cover between fuel checks before fuel is burned. */
    public static final double FUEL_BURN_DISTANCE_SQUARED = 0.25;

    private static final double MAX_ALTITUDE_CORRECTION = 0.4;
    private static final double ALTITUDE_CORRECTION_RATE = 0.02;

    private TransportTuning() {
    }

    /**
     * Ensures a requested speed value stays within a safe range.
     *
     * @param speed the configured speed value
     * @return the clamped speed between 0.1 and 5.0
     */
    public static double clampSpeed(double speed) {
        if (!(speed >= 0.1)) {
            return 0.1;
        }
        if (speed > 5.0) {
            return 5.0;
        }
        return speed;
    }

    /**
     * Limits the configured runway length to a range that is cheap to scan.
     *
     * @param length the configured runway length in blocks
     * @return the length clamped between 0 and {@link #MAX_RUNWAY_LENGTH}
     */
    public static int clampRunwayLength(int length) {
        return Math.max(0, Math.min(MAX_RUNWAY_LENGTH, length));
    }

    /**
     * Converts a player's yaw into a horizontal unit direction.
     *
     * <p>Unlike normalising a look vector with its Y component removed, this never produces a non-finite result
     * when the player looks straight up or down.</p>
     *
     * @param yaw the yaw in degrees
     * @return a two element array holding the X and Z components of the unit direction
     */
    public static double[] horizontalDirection(float yaw) {
        double radians = Math.toRadians(yaw);
        return new double[] {-Math.sin(radians), Math.cos(radians)};
    }

    /**
     * Calculates the vertical velocity of a flying vehicle for one tick.
     *
     * <p>The pilot's pitch steers the vehicle up and down. When {@code autoClimb} is set the vehicle is also pulled
     * towards the target altitude; otherwise the target altitude acts as a ceiling the vehicle cannot climb past.</p>
     *
     * @param pitch the pilot's pitch in degrees, negative when looking up
     * @param speedPerTick the horizontal speed in blocks per tick
     * @param altitude the vehicle's current Y coordinate
     * @param targetAltitude the cruise or launch altitude
     * @param autoClimb whether the vehicle steers itself towards the target altitude
     * @return the vertical velocity in blocks per tick
     */
    public static double verticalVelocity(float pitch, double speedPerTick, double altitude, double targetAltitude,
                                          boolean autoClimb) {
        double vertical = -Math.sin(Math.toRadians(pitch)) * (speedPerTick / 2);
        if (autoClimb) {
            double correction = (targetAltitude - altitude) * ALTITUDE_CORRECTION_RATE;
            vertical += Math.max(-MAX_ALTITUDE_CORRECTION, Math.min(MAX_ALTITUDE_CORRECTION, correction));
        } else if (altitude >= targetAltitude && vertical > 0) {
            vertical = 0;
        }
        return Double.isFinite(vertical) ? vertical : 0;
    }

    /**
     * Works out how much fuel a car has left after one fuel check.
     *
     * @param fuel the fuel before the check
     * @param distanceSquared the squared distance travelled since the previous check
     * @return the remaining fuel, one unit lower if the car moved and never below zero
     */
    public static int burnFuel(int fuel, double distanceSquared) {
        if (distanceSquared >= FUEL_BURN_DISTANCE_SQUARED) {
            return Math.max(0, fuel - 1);
        }
        return Math.max(0, fuel);
    }

    /**
     * Chooses the altitude spaceships climb to, keeping it inside the usable part of the world.
     *
     * @param minHeight the lowest buildable Y coordinate of the world
     * @param maxHeight the exclusive upper build limit of the world
     * @param logicalHeight the logical height of the dimension (for example 128 in the Nether)
     * @return the launch altitude, at most 240 and 16 blocks below the usable ceiling
     */
    public static double spaceshipAltitude(int minHeight, int maxHeight, int logicalHeight) {
        int ceiling = Math.min(maxHeight, minHeight + logicalHeight);
        return Math.max(minHeight, Math.min(ceiling - 16, 240));
    }

    /**
     * Chooses the altitude of the orbital arrival pad so it always fits inside the world.
     *
     * @param spawnY the Y coordinate of the world spawn
     * @param minHeight the lowest buildable Y coordinate of the world
     * @param maxHeight the exclusive upper build limit of the world
     * @return the pad Y coordinate, at least 200 where the world allows it and always leaving room to stand
     */
    public static int dockAltitude(int spawnY, int minHeight, int maxHeight) {
        int desired = Math.max(spawnY, 200);
        return Math.max(minHeight, Math.min(desired, maxHeight - 4));
    }
}
