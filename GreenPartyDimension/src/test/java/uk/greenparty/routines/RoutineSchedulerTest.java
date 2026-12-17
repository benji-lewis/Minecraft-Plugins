package uk.greenparty.routines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import uk.greenparty.routines.RoutineScheduler.Candidate;

/**
 * Tests for {@link RoutineScheduler}, the decision logic of the autonomous director.
 */
class RoutineSchedulerTest {

    @Test
    void nothingIsPickedWhenThereAreNoCandidates() {
        assertNull(RoutineScheduler.pick(List.of(), null, new Random(1)));
    }

    @Test
    void zeroWeightRoutinesAreNeverPicked() {
        List<Candidate> candidates = List.of(new Candidate("manual_only", 0), new Candidate("also_manual", -3));
        assertNull(RoutineScheduler.pick(candidates, null, new Random(1)));

        List<Candidate> mixed = List.of(new Candidate("manual_only", 0), new Candidate("show", 2));
        Random random = new Random(7);
        for (int i = 0; i < 200; i++) {
            assertEquals("show", RoutineScheduler.pick(mixed, null, random));
        }
    }

    @Test
    void picksFollowTheWeights() {
        List<Candidate> candidates = List.of(new Candidate("common", 9), new Candidate("rare", 1));
        Map<String, Integer> counts = new HashMap<>();
        Random random = new Random(42);
        for (int i = 0; i < 10_000; i++) {
            counts.merge(RoutineScheduler.pick(candidates, null, random), 1, Integer::sum);
        }
        assertTrue(counts.get("common") > 8_700 && counts.get("common") < 9_300, counts.toString());
        assertTrue(counts.get("rare") > 700, counts.toString());
    }

    @Test
    void theRoutineThatJustRanIsLessLikelyButStillPossible() {
        Candidate a = new Candidate("a", 8);
        Candidate b = new Candidate("b", 8);
        assertEquals(8, RoutineScheduler.effectiveWeight(a, null));
        assertEquals(2, RoutineScheduler.effectiveWeight(a, "a"));
        assertEquals(8, RoutineScheduler.effectiveWeight(b, "a"));
        assertEquals(1, RoutineScheduler.effectiveWeight(new Candidate("tiny", 1), "tiny"));

        Map<String, Integer> counts = new HashMap<>();
        Random random = new Random(3);
        for (int i = 0; i < 10_000; i++) {
            counts.merge(RoutineScheduler.pick(List.of(a, b), "a", random), 1, Integer::sum);
        }
        assertTrue(counts.get("b") > counts.get("a") * 3, counts.toString());
        assertTrue(counts.get("a") > 0);
    }

    @Test
    void aSingleCandidateIsAlwaysPickedEvenIfItJustRan() {
        assertEquals("only", RoutineScheduler.pick(List.of(new Candidate("only", 5)), "only", new Random(9)));
    }

    @Test
    void gapStaysWithinItsBounds() {
        Random random = new Random(11);
        long lowest = Long.MAX_VALUE;
        long highest = Long.MIN_VALUE;
        for (int i = 0; i < 5_000; i++) {
            long gap = RoutineScheduler.nextGap(1200, 3600, random);
            lowest = Math.min(lowest, gap);
            highest = Math.max(highest, gap);
        }
        assertTrue(lowest >= 1200 && highest <= 3600, lowest + ".." + highest);
        assertTrue(highest - lowest > 2000, "gaps should vary: " + lowest + ".." + highest);
    }

    @Test
    void gapToleratesOddConfiguration() {
        Random random = new Random(5);
        assertEquals(600, RoutineScheduler.nextGap(600, 600, random));
        assertEquals(900, RoutineScheduler.nextGap(900, 100, random), "max below min counts as min");
        assertEquals(0, RoutineScheduler.nextGap(-50, -10, random));
    }

    @Test
    void watchdogAllowsThreeTimesTheDurationAndAtLeastFiveMinutes() {
        assertFalse(RoutineScheduler.hasOverrun(0, 6000, 400), "short routines get five minutes");
        assertTrue(RoutineScheduler.hasOverrun(0, 6001, 400));
        assertFalse(RoutineScheduler.hasOverrun(1000, 1000 + 12600, 4200));
        assertTrue(RoutineScheduler.hasOverrun(1000, 1000 + 12601, 4200));
    }
}
