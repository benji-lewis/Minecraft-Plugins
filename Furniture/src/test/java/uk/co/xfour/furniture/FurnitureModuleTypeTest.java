package uk.co.xfour.furniture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Tests for the module recipe data.
 */
class FurnitureModuleTypeTest {
    @Test
    void fromKeyIsCaseInsensitiveAndRejectsUnknownKeys() {
        assertSame(FurnitureModuleType.SEATING, FurnitureModuleType.fromKey("seating"));
        assertSame(FurnitureModuleType.BATHROOM, FurnitureModuleType.fromKey("Bathroom"));
        assertNull(FurnitureModuleType.fromKey("tuning"));
        assertNull(FurnitureModuleType.fromKey(null));
    }

    @Test
    void everyRecipeShapeIsThreeByThreeAndFullyMapped() {
        for (FurnitureModuleType type : FurnitureModuleType.values()) {
            String[] shape = type.getRecipeShape();
            assertEquals(3, shape.length, type + " recipe rows");
            Set<Character> used = new HashSet<>();
            for (String row : shape) {
                assertEquals(3, row.length(), type + " recipe row width");
                for (char symbol : row.toCharArray()) {
                    if (symbol != ' ') {
                        used.add(symbol);
                    }
                }
            }
            assertEquals(used, type.getIngredients().keySet(), type + " ingredient symbols");
            assertTrue(FurnitureRegistry.isValidItemKey(type.getKey()), type + " key");
        }
    }
}
