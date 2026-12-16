package uk.greenparty.routines;

/**
 * Pure maths for the teleport-based NPC walking used by the routine and schedule systems.
 *
 * <p>Kept free of Bukkit types so the arrival and step logic can be unit tested.</p>
 */
public final class MovementMath {

    private MovementMath() {
    }

    /**
     * Returns the distance between two points ignoring height.
     *
     * @param x1 first point X
     * @param z1 first point Z
     * @param x2 second point X
     * @param z2 second point Z
     * @return the horizontal (X/Z plane) distance
     */
    public static double horizontalDistance(double x1, double z1, double x2, double z2) {
        double dx = x2 - x1;
        double dz = z2 - z1;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * Computes the next X/Z position when walking from the current point towards a target.
     *
     * <p>The step never overshoots: if the target is closer than {@code speed} the target
     * itself is returned. When the two points coincide the current point is returned, so the
     * result never contains {@code NaN} (the original implementation divided by zero here and
     * produced a non-finite teleport location).</p>
     *
     * @param currentX current X
     * @param currentZ current Z
     * @param targetX  destination X
     * @param targetZ  destination Z
     * @param speed    maximum distance to travel in this step; values &lt;= 0 mean "do not move"
     * @return a two element array {@code {x, z}} with the new position
     */
    public static double[] stepTowards(double currentX, double currentZ,
                                       double targetX, double targetZ, double speed) {
        double distance = horizontalDistance(currentX, currentZ, targetX, targetZ);
        if (distance <= 0 || speed <= 0) {
            return new double[]{currentX, currentZ};
        }
        if (distance <= speed) {
            return new double[]{targetX, targetZ};
        }
        double ratio = speed / distance;
        return new double[]{
            currentX + (targetX - currentX) * ratio,
            currentZ + (targetZ - currentZ) * ratio
        };
    }

    /**
     * Returns the Minecraft yaw (degrees) that faces from one point towards another.
     *
     * @param fromX origin X
     * @param fromZ origin Z
     * @param toX   target X
     * @param toZ   target Z
     * @return the yaw in degrees, where 0 faces +Z (south)
     */
    public static float yawTowards(double fromX, double fromZ, double toX, double toZ) {
        return (float) Math.toDegrees(Math.atan2(-(toX - fromX), toZ - fromZ));
    }

    /**
     * Decides whether a routine is still cooling down.
     *
     * @param lastRunTick   server tick at which the routine last completed, or {@code null}
     *                      if it has not run since the server started
     * @param currentTick   the current server tick
     * @param cooldownTicks the configured cooldown in ticks
     * @return {@code true} if the routine must not start yet
     */
    public static boolean isOnCooldown(Long lastRunTick, long currentTick, long cooldownTicks) {
        if (lastRunTick == null || cooldownTicks <= 0) {
            return false;
        }
        return currentTick - lastRunTick < cooldownTicks;
    }
}
