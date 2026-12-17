package uk.greenparty.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link AtomicFileWriter}.
 */
class AtomicFileWriterTest {

    @TempDir
    Path dir;

    private long fileCount() throws IOException {
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    @Test
    void writesContentAndLeavesNoTemporaryFile() throws IOException {
        File target = dir.resolve("data.json").toFile();
        try (AtomicFileWriter writer = new AtomicFileWriter(target)) {
            writer.write("{\"credits\": 5}");
        }
        assertEquals("{\"credits\": 5}", Files.readString(target.toPath(), StandardCharsets.UTF_8));
        assertEquals(1, fileCount(), "the temporary file must be gone after close");
    }

    @Test
    void targetKeepsOldContentUntilClose() throws IOException {
        File target = dir.resolve("data.json").toFile();
        Files.writeString(target.toPath(), "old");
        AtomicFileWriter writer = new AtomicFileWriter(target);
        writer.write("new content");
        writer.flush();
        assertEquals("old", Files.readString(target.toPath()), "target must not change before close");
        writer.close();
        assertEquals("new content", Files.readString(target.toPath()));
    }

    @Test
    void abortLeavesExistingFileUntouched() throws IOException {
        File target = dir.resolve("data.json").toFile();
        Files.writeString(target.toPath(), "precious");
        try (AtomicFileWriter writer = new AtomicFileWriter(target)) {
            writer.write("half-written garb");
            writer.abort();
        }
        assertEquals("precious", Files.readString(target.toPath()));
        assertEquals(1, fileCount(), "the temporary file must be deleted on abort");
    }

    @Test
    void createsMissingParentDirectories() throws IOException {
        File target = dir.resolve("playerdata/nested/quests.json").toFile();
        assertFalse(target.getParentFile().exists());
        try (AtomicFileWriter writer = new AtomicFileWriter(target)) {
            writer.write("x");
        }
        assertTrue(target.isFile());
    }

    @Test
    void writesUtf8RegardlessOfPlatformDefault() throws IOException {
        File target = dir.resolve("names.json").toFile();
        try (AtomicFileWriter writer = new AtomicFileWriter(target)) {
            writer.write("\u00a7a\u267b Recycling");
        }
        assertEquals("\u00a7a\u267b Recycling", Files.readString(target.toPath(), StandardCharsets.UTF_8));
    }
}
