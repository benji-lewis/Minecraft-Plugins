package uk.co.xfour.creeperconsent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

class ResourceUpdaterTest {

    private static final String V1 = "# Header\nspeed: 1\nmessages:\n  hello: Hi\n";
    private static final String V2 = "# Header\nspeed: 1\n# Brand new\nlimit: 5\nmessages:\n  hello: Hi\n  bye: Bye\n";

    @TempDir
    Path dir;

    private Path config() {
        return dir.resolve("config.yml");
    }

    private Path hashes() {
        return dir.resolve(".shipped").resolve("config.yml.sha256");
    }

    @Test
    void createsMissingFile() throws Exception {
        assertEquals(ResourceUpdater.Outcome.CREATED, ResourceUpdater.sync(config(), V1, hashes()));
        assertEquals(V1, Files.readString(config()));
    }

    @Test
    void replacesUntouchedDefaultsWithNewVersion() throws Exception {
        ResourceUpdater.sync(config(), V1, hashes());
        assertEquals(ResourceUpdater.Outcome.REPLACED, ResourceUpdater.sync(config(), V2, hashes()));
        assertEquals(V2, Files.readString(config()));
    }

    @Test
    void sameVersionIsUnchanged() throws Exception {
        ResourceUpdater.sync(config(), V2, hashes());
        assertEquals(ResourceUpdater.Outcome.UNCHANGED, ResourceUpdater.sync(config(), V2, hashes()));
    }

    @Test
    void mergesNewKeysIntoEditedFileAndKeepsUserValues() throws Exception {
        ResourceUpdater.sync(config(), V1, hashes());
        Files.writeString(config(), "# Header\nspeed: 9\nmessages:\n  hello: Yo\n");

        assertEquals(ResourceUpdater.Outcome.MERGED, ResourceUpdater.sync(config(), V2, hashes()));

        YamlConfiguration merged = YamlConfiguration.loadConfiguration(config().toFile());
        assertEquals(9, merged.getInt("speed"));
        assertEquals("Yo", merged.getString("messages.hello"));
        assertEquals(5, merged.getInt("limit"));
        assertEquals("Bye", merged.getString("messages.bye"));
        assertTrue(Files.readString(config()).contains("Brand new"), "comment travels with the new key");
        assertTrue(Files.exists(dir.resolve("config.yml.bak")));
        assertTrue(Files.readString(dir.resolve("config.yml.bak")).contains("speed: 9"));
    }

    @Test
    void mergeIsIdempotent() throws Exception {
        ResourceUpdater.sync(config(), V1, hashes());
        Files.writeString(config(), "speed: 9\n");
        ResourceUpdater.sync(config(), V2, hashes());
        assertEquals(ResourceUpdater.Outcome.UNCHANGED, ResourceUpdater.sync(config(), V2, hashes()));
    }

    @Test
    void legacyFileWithoutRecordedHashIsMergedNotReplaced() throws Exception {
        Files.writeString(config(), "speed: 3\n");
        assertEquals(ResourceUpdater.Outcome.MERGED, ResourceUpdater.sync(config(), V2, hashes()));
        assertEquals(3, YamlConfiguration.loadConfiguration(config().toFile()).getInt("speed"));
    }

    @Test
    void mergeSkipsKeysUnderAUserValue() {
        YamlConfiguration live = new YamlConfiguration();
        live.set("messages", "plain text");
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("messages.hello", "Hi");

        assertEquals(0, ResourceUpdater.mergeMissing(live, defaults));
        assertEquals("plain text", live.getString("messages"));
        assertFalse(live.contains("messages.hello"));
    }

    @Test
    void invalidYamlIsReportedAndFileLeftAlone() throws Exception {
        Files.writeString(config(), "speed: [unclosed\n");
        try {
            ResourceUpdater.sync(config(), V2, hashes());
        } catch (org.bukkit.configuration.InvalidConfigurationException expected) {
            assertEquals("speed: [unclosed\n", Files.readString(config()));
            return;
        }
        throw new AssertionError("expected InvalidConfigurationException");
    }
}
