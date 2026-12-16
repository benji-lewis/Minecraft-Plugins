package uk.co.xfour.worldcraft.flags;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for persisting flag map ids.
 */
class FlagMapStoreTest {
    private static final Logger LOGGER = Logger.getLogger("FlagMapStoreTest");

    @Test
    void mapIdsSurviveAReload(@TempDir Path directory) {
        File file = directory.resolve("data").resolve("flag-maps.yml").toFile();
        FlagMapStore store = new FlagMapStore(file, LOGGER);
        store.load();
        assertTrue(store.getMapIds().isEmpty());
        assertNull(store.getMapId("gb"));

        store.setMapId("GB", 12);
        store.setMapId("fr", 0);
        store.setMapId("gb", 15);

        FlagMapStore reloaded = new FlagMapStore(file, LOGGER);
        reloaded.load();
        assertEquals(Map.of("gb", 15, "fr", 0), reloaded.getMapIds());
        assertEquals(15, reloaded.getMapId("Gb"));
    }
}
