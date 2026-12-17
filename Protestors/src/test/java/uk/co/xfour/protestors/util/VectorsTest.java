package uk.co.xfour.protestors.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class VectorsTest {
    @Test
    void fleesDirectlyAwayFromThreat() {
        Vector direction = Vectors.horizontalAwayFrom(new Vector(5, 64, 0), new Vector(0, 70, 0), new Random(1L));

        assertEquals(1.0, direction.getX(), 1.0E-9);
        assertEquals(0.0, direction.getY(), 1.0E-9);
        assertEquals(0.0, direction.getZ(), 1.0E-9);
    }

    @Test
    void overlappingPositionsStillGiveFiniteUnitDirection() {
        Vector position = new Vector(3, 64, 3);

        Vector direction = Vectors.horizontalAwayFrom(position, position.clone(), new Random(1L));

        assertTrue(Double.isFinite(direction.getX()) && Double.isFinite(direction.getZ()));
        assertEquals(1.0, direction.length(), 1.0E-9);
        assertEquals(0.0, direction.getY(), 1.0E-9);
    }

    @Test
    void randomOffsetStaysWithinBounds() {
        Random random = new Random(3L);
        for (int i = 0; i < 1_000; i++) {
            Vector offset = Vectors.randomHorizontalOffset(random, 3.0, 6.0);
            assertEquals(0.0, offset.getY());
            assertTrue(offset.length() >= 3.0 - 1.0E-9 && offset.length() <= 6.0 + 1.0E-9);
        }
    }
}
