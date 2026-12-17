package uk.co.xfour.spacetravel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Tests for launch pad position storage helpers.
 */
class LaunchPadIndexTest {
    @Test
    void packIsUniqueForEveryBlockInAChunk() {
        Set<Integer> seen = new HashSet<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = -64; y < 320; y++) {
                    assertTrue(seen.add(LaunchPadIndex.pack(x, y, z)));
                }
            }
        }
    }

    @Test
    void packUsesChunkRelativeCoordinates() {
        assertEquals(LaunchPadIndex.pack(3, 70, 5), LaunchPadIndex.pack(16 + 3, 70, -32 + 5));
        assertEquals(LaunchPadIndex.pack(15, 70, 15), LaunchPadIndex.pack(-1, 70, -1));
    }

    @Test
    void addContainsAndRemoveRoundTrip() {
        int first = LaunchPadIndex.pack(1, 64, 1);
        int second = LaunchPadIndex.pack(2, -10, 9);
        int[] positions = LaunchPadIndex.add(null, first);
        positions = LaunchPadIndex.add(positions, second);
        assertTrue(LaunchPadIndex.contains(positions, first));
        assertTrue(LaunchPadIndex.contains(positions, second));
        assertSame(positions, LaunchPadIndex.add(positions, first));
        positions = LaunchPadIndex.remove(positions, first);
        assertArrayEquals(new int[] {second}, positions);
        assertFalse(LaunchPadIndex.contains(positions, first));
    }

    @Test
    void handlesMissingData() {
        assertFalse(LaunchPadIndex.contains(null, 1));
        assertArrayEquals(new int[0], LaunchPadIndex.remove(null, 1));
        assertArrayEquals(new int[0], LaunchPadIndex.remove(new int[] {7}, 7));
    }
}
