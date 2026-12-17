package uk.co.xfour.furniture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for furniture registry helpers.
 */
class FurnitureRegistryTest {
    @Test
    void normaliseLimitClampsToSupportedRange() {
        assertEquals(4, FurnitureRegistry.normaliseLimit(0));
        assertEquals(4, FurnitureRegistry.normaliseLimit(-10));
        assertEquals(48, FurnitureRegistry.normaliseLimit(100));
        assertEquals(24, FurnitureRegistry.normaliseLimit(24));
    }

    @Test
    void itemKeysMustBeUsableInNamespacedKeys() {
        assertTrue(FurnitureRegistry.isValidItemKey("oak-armchair"));
        assertTrue(FurnitureRegistry.isValidItemKey("lamp_2.0"));
        assertFalse(FurnitureRegistry.isValidItemKey("Oak-Armchair"));
        assertFalse(FurnitureRegistry.isValidItemKey("oak armchair"));
        assertFalse(FurnitureRegistry.isValidItemKey("oak:armchair"));
        assertFalse(FurnitureRegistry.isValidItemKey(""));
        assertFalse(FurnitureRegistry.isValidItemKey(null));
    }

    @Test
    void limitItemsEnforcesLimitAndDropsDuplicatesAndBlanks() {
        List<String> items = Arrays.asList("rug", " vase ", "rug", "", null, "clock", "mirror");
        assertEquals(List.of("rug", "vase", "clock", "mirror"), FurnitureRegistry.limitItems(items, 10));
        assertEquals(List.of("rug", "vase"), FurnitureRegistry.limitItems(items, 2));
        assertEquals(List.of(), FurnitureRegistry.limitItems(List.of(), 4));
    }

    @Test
    void displayNamesAreTitleCased() {
        assertEquals("Oak Armchair", FurnitureRegistry.toDisplayName("oak-armchair"));
        assertEquals("Rug", FurnitureRegistry.toDisplayName("rug"));
        assertEquals("Glass Console Table", FurnitureRegistry.toDisplayName("glass--console_table"));
    }

    @Test
    void blockKeyNamesAreUniquePerPositionAndValid() {
        assertEquals("furniture-block-1-64-3", FurnitureRegistry.blockKeyName(1, 64, 3));
        assertNotEquals(FurnitureRegistry.blockKeyName(1, -2, 3), FurnitureRegistry.blockKeyName(-1, 2, 3));
        assertNotEquals(FurnitureRegistry.blockKeyName(11, 1, 1), FurnitureRegistry.blockKeyName(1, 11, 1));
        assertTrue(FurnitureRegistry.isValidItemKey(FurnitureRegistry.blockKeyName(-30000000, -64, 29999999)));
    }

    @Test
    void giveAmountRejectsInvalidAndOversizedValues() {
        assertEquals(1, FurnitureRegistry.parseGiveAmount("1"));
        assertEquals(FurnitureRegistry.MAX_GIVE_AMOUNT,
                FurnitureRegistry.parseGiveAmount(String.valueOf(FurnitureRegistry.MAX_GIVE_AMOUNT)));
        assertEquals(-1, FurnitureRegistry.parseGiveAmount("0"));
        assertEquals(-1, FurnitureRegistry.parseGiveAmount("-5"));
        assertEquals(-1, FurnitureRegistry.parseGiveAmount("2000000000"));
        assertEquals(-1, FurnitureRegistry.parseGiveAmount("99999999999999"));
        assertEquals(-1, FurnitureRegistry.parseGiveAmount("two"));
    }

    @Test
    void splitIntoStacksNeverExceedsMaxStackSize() {
        assertEquals(List.of(64, 64, 2), FurnitureRegistry.splitIntoStacks(130, 64));
        assertEquals(List.of(1, 1, 1), FurnitureRegistry.splitIntoStacks(3, 1));
        assertEquals(List.of(5), FurnitureRegistry.splitIntoStacks(5, 64));
        assertEquals(List.of(), FurnitureRegistry.splitIntoStacks(0, 64));
    }
}
