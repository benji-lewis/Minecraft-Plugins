package uk.greenparty.util;

import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * A UTF-8 {@link java.io.Writer} that never leaves a half-written data file behind.
 *
 * <p>Content is written to a sibling temporary file ({@code <name>.tmp}) and only moved over
 * the real target when the writer is closed. If the server crashes or is killed while a save
 * is in progress, the previous version of the file is still intact, so player data is not
 * replaced by a truncated (and therefore unparseable) JSON document.</p>
 *
 * <p>Intended as a drop-in replacement for {@code new FileWriter(file)} inside a
 * try-with-resources block. Call {@link #abort()} before closing to discard the pending
 * content instead of committing it.</p>
 */
public class AtomicFileWriter extends OutputStreamWriter {

    private final Path target;
    private final Path temp;
    private boolean aborted;
    private boolean closed;

    /**
     * Opens a writer whose content replaces {@code target} when the writer is closed.
     * Missing parent directories are created.
     *
     * @param target the file that should receive the content on {@link #close()}
     * @throws IOException if the parent directory or the temporary file cannot be created
     */
    public AtomicFileWriter(File target) throws IOException {
        this(target.toPath(), tempPathFor(target.toPath()));
    }

    private AtomicFileWriter(Path target, Path temp) throws IOException {
        super(Files.newOutputStream(prepare(temp)), StandardCharsets.UTF_8);
        this.target = target;
        this.temp = temp;
    }

    private static Path tempPathFor(Path target) {
        return target.resolveSibling(target.getFileName().toString() + ".tmp");
    }

    private static Path prepare(Path temp) throws IOException {
        Path parent = temp.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        return temp;
    }

    /**
     * Discards everything written so far. The target file is left untouched when the
     * writer is subsequently closed.
     */
    public void abort() {
        aborted = true;
    }

    /**
     * Flushes the temporary file and moves it over the target file. If {@link #abort()} was
     * called the temporary file is deleted instead.
     *
     * @throws IOException if flushing or replacing the target file fails
     */
    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        try {
            super.close();
        } catch (IOException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
        if (aborted) {
            Files.deleteIfExists(temp);
            return;
        }
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
