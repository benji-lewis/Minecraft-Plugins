package uk.greenparty.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link StructurePlacement}: the ground a structure is founded on.
 */
class StructurePlacementTest {

    @Test
    void soilAndStoneAreTerrain() {
        assertTrue(StructurePlacement.isTerrain(Material.GRASS_BLOCK));
        assertTrue(StructurePlacement.isTerrain(Material.DIRT));
        assertTrue(StructurePlacement.isTerrain(Material.STONE));
    }

    @Test
    void treesPlantsAndDecorationsAreNotTerrain() {
        // These sit on the Verdant Utopia's surface and used to lift a structure into the air.
        assertFalse(StructurePlacement.isTerrain(Material.OAK_LOG));
        assertFalse(StructurePlacement.isTerrain(Material.OAK_LEAVES));
        assertFalse(StructurePlacement.isTerrain(Material.COMPOSTER));
        assertFalse(StructurePlacement.isTerrain(Material.GREEN_WOOL));
        assertFalse(StructurePlacement.isTerrain(Material.SHORT_GRASS));
        assertFalse(StructurePlacement.isTerrain(Material.AIR));
        assertFalse(StructurePlacement.isTerrain(null));
    }

    @Test
    void theStructuresOwnMaterialsAreNotTerrain() {
        // Otherwise a rebuild would found the new building on the roof of the old one.
        assertFalse(StructurePlacement.isTerrain(Material.MOSSY_COBBLESTONE));
        assertFalse(StructurePlacement.isTerrain(Material.OAK_PLANKS));
        assertFalse(StructurePlacement.isTerrain(Material.EMERALD_BLOCK));
        assertFalse(StructurePlacement.isTerrain(Material.GREEN_TERRACOTTA));
        assertFalse(StructurePlacement.isTerrain(Material.WHITE_CONCRETE));
        assertFalse(StructurePlacement.isTerrain(Material.GLASS));
        assertFalse(StructurePlacement.isTerrain(Material.STONE_BRICKS));
        assertFalse(StructurePlacement.isTerrain(Material.POLISHED_BLACKSTONE));
        assertFalse(StructurePlacement.isTerrain(Material.BARREL));
    }

    @Test
    void medianIgnoresAFewOddColumns() {
        // Flat ground at 55 with a couple of samples that hit something unusual.
        List<Integer> samples = new ArrayList<>(List.of(55, 55, 55, 55, 55, 55, 55, 61, 62, 40));
        assertEquals(55, StructurePlacement.median(samples));
    }

    @Test
    void medianOfAnEvenCountIsTheLowerMiddleSample() {
        assertEquals(55, StructurePlacement.median(List.of(56, 55)));
        assertEquals(60, StructurePlacement.median(List.of(60)));
    }

    @Test
    void medianDoesNotReorderItsInput() {
        List<Integer> samples = new ArrayList<>(List.of(3, 1, 2));
        StructurePlacement.median(samples);
        assertEquals(List.of(3, 1, 2), samples);
    }

    @Test
    void medianNeedsAtLeastOneSample() {
        assertThrows(IllegalArgumentException.class, () -> StructurePlacement.median(List.of()));
    }
}
