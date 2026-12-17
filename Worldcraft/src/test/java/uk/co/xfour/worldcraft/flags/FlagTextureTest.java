package uk.co.xfour.worldcraft.flags;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for procedural flag textures.
 */
class FlagTextureTest {
    private static boolean sameImage(BufferedImage first, BufferedImage second) {
        for (int x = 0; x < first.getWidth(); x++) {
            for (int y = 0; y < first.getHeight(); y++) {
                if (first.getRGB(x, y) != second.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void proceduralFlagsAreDeterministicAndCaseInsensitive() {
        ProceduralFlagGenerator generator = new ProceduralFlagGenerator();
        assertTrue(sameImage(generator.generate("gb"), generator.generate("GB")));
        assertFalse(sameImage(generator.generate("gb"), generator.generate("fr")));
    }

    @Test
    void proceduralFlagsCoverTheWholeMapWithoutTransparentGaps() {
        ProceduralFlagGenerator generator = new ProceduralFlagGenerator();
        for (char first = 'a'; first <= 'z'; first++) {
            for (char second = 'a'; second <= 'z'; second++) {
                String code = "" + first + second;
                BufferedImage image = generator.generate(code);
                assertEquals(128, image.getWidth());
                assertEquals(128, image.getHeight());
                for (int i = 0; i < 128; i++) {
                    assertEquals(0xFF, image.getRGB(i, 127) >>> 24, code + " bottom edge");
                    assertEquals(0xFF, image.getRGB(127, i) >>> 24, code + " right edge");
                }
            }
        }
    }

    @Test
    void proceduralModeNeedsNoNetworkOrCache() {
        FlagTextureService service = new FlagTextureService(null, "http://invalid.invalid/{code}.png",
                Duration.ZERO, FlagTextureService.TextureMode.PROCEDURAL);
        BufferedImage image = service.loadFlagImage("DE");
        assertEquals(128, image.getWidth());
        assertEquals(128, image.getHeight());
        assertTrue(sameImage(image, service.loadFlagImage("de")));
    }
}
