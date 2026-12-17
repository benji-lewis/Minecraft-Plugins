package uk.greenparty.routines;

import java.util.List;
import java.util.Random;

/**
 * The decision logic of the autonomous routine director: which routine to perform next and
 * how long to wait before the one after.
 *
 * <p>Free of Bukkit types so the choices can be unit tested. {@link RoutineManager} decides
 * which routines are <em>eligible</em> (off cooldown, councillors free, conditions met) and
 * this class picks among them.</p>
 */
public final class RoutineScheduler {

    /** The weight of the routine performed last is divided by this, so shows do not repeat. */
    static final int REPEAT_PENALTY = 4;

    private RoutineScheduler() {
    }

    /**
     * A routine that could start right now.
     *
     * @param name   the routine name
     * @param weight its configured scheduling weight
     */
    public record Candidate(String name, int weight) {
    }

    /**
     * Returns the weight a candidate is drawn with.
     *
     * @param candidate   the candidate
     * @param lastRoutine the routine the director started last, or {@code null}
     * @return zero for routines that are never auto-scheduled, otherwise at least one
     */
    public static int effectiveWeight(Candidate candidate, String lastRoutine) {
        if (candidate.weight() <= 0) {
            return 0;
        }
        if (candidate.name().equals(lastRoutine)) {
            return Math.max(1, candidate.weight() / REPEAT_PENALTY);
        }
        return candidate.weight();
    }

    /**
     * Picks the next routine at random, in proportion to the candidates' weights.
     *
     * @param candidates  the eligible routines
     * @param lastRoutine the routine the director started last, or {@code null}
     * @param random      the source of randomness
     * @return the name of the chosen routine, or {@code null} if nothing can be chosen
     */
    public static String pick(List<Candidate> candidates, String lastRoutine, Random random) {
        int total = 0;
        for (Candidate candidate : candidates) {
            total += effectiveWeight(candidate, lastRoutine);
        }
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (Candidate candidate : candidates) {
            roll -= effectiveWeight(candidate, lastRoutine);
            if (roll < 0) {
                return candidate.name();
            }
        }
        return null; // unreachable: the weights sum to total
    }

    /**
     * Chooses the pause before the director's next performance.
     *
     * @param minTicks the shortest pause; negative values count as zero
     * @param maxTicks the longest pause; values below {@code minTicks} count as {@code minTicks}
     * @param random   the source of randomness
     * @return a pause between the two bounds, inclusive
     */
    public static long nextGap(long minTicks, long maxTicks, Random random) {
        long min = Math.max(0, minTicks);
        long max = Math.max(min, maxTicks);
        if (max == min) {
            return min;
        }
        return min + (long) (random.nextDouble() * (max - min + 1));
    }

    /**
     * Decides whether a running routine has overrun so badly that it must be stopped.
     *
     * @param startedTick   the server tick the routine started at
     * @param currentTick   the current server tick
     * @param durationTicks the routine's expected duration
     * @return {@code true} once the routine has run for three times its expected duration
     *         (and never sooner than five minutes)
     */
    public static boolean hasOverrun(long startedTick, long currentTick, long durationTicks) {
        long allowance = Math.max(6000L, durationTicks * 3L);
        return currentTick - startedTick > allowance;
    }
}
