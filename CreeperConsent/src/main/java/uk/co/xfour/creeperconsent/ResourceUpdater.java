package uk.co.xfour.creeperconsent;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.logging.Level;

/**
 * Keeps a bundled YAML resource (for example {@code config.yml}) in the plugin data folder up to
 * date when a new plugin version is installed.
 *
 * <p>The rules are:
 * <ul>
 *   <li>No file yet: the bundled one is written.</li>
 *   <li>The file is still exactly what an earlier version shipped (nobody edited it): it is
 *       replaced by the new bundled file, so new comments and defaults arrive in full.</li>
 *   <li>The file was edited: every value is kept, keys that are new in this version are added
 *       (with their comments) and the previous file is saved as {@code <name>.bak}.</li>
 * </ul>
 * The hash of the last bundled copy is remembered in {@code .shipped/<name>.sha256}.
 */
public final class ResourceUpdater {

    /** What {@link #sync(Path, String, Path)} did to the file. */
    public enum Outcome {
        /** The file did not exist and was written. */
        CREATED,
        /** The file was an untouched earlier default and was replaced. */
        REPLACED,
        /** New keys were merged into an edited file. */
        MERGED,
        /** Nothing needed changing. */
        UNCHANGED
    }

    private ResourceUpdater() {
    }

    /**
     * Brings {@code resourceName} in the plugin data folder in line with the copy bundled in the
     * jar. Failures are logged and never stop the plugin from starting.
     *
     * @param plugin the owning plugin
     * @param resourceName the resource path inside the jar, for example {@code config.yml}
     * @return what happened, or {@link Outcome#UNCHANGED} if the resource is missing or failed
     */
    public static Outcome update(JavaPlugin plugin, String resourceName) {
        try (InputStream in = plugin.getResource(resourceName)) {
            if (in == null) {
                plugin.getLogger().warning("No bundled " + resourceName + " to update from.");
                return Outcome.UNCHANGED;
            }
            String bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Path dataFolder = plugin.getDataFolder().toPath();
            Files.createDirectories(dataFolder);
            Path target = dataFolder.resolve(resourceName);
            Path hashFile = dataFolder.resolve(".shipped").resolve(resourceName + ".sha256");
            Outcome outcome = sync(target, bundled, hashFile);
            switch (outcome) {
                case CREATED -> plugin.getLogger().info("Created " + resourceName + ".");
                case REPLACED -> plugin.getLogger().info("Updated " + resourceName + " to the new defaults.");
                case MERGED -> plugin.getLogger().info("Merged new options into " + resourceName
                        + " (previous copy saved as " + resourceName + ".bak).");
                default -> { }
            }
            return outcome;
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.WARNING, "Could not update " + resourceName
                    + "; leaving it as it is.", e);
            return Outcome.UNCHANGED;
        }
    }

    /**
     * Core of the update, free of any server types so it can be unit tested.
     *
     * @param target the file in the data folder
     * @param bundled the text of the copy bundled in the jar
     * @param hashFile where the hash of the last bundled copy is remembered
     * @return what was done
     * @throws IOException if reading or writing fails
     * @throws InvalidConfigurationException if an edited file is not valid YAML
     */
    public static Outcome sync(Path target, String bundled, Path hashFile)
            throws IOException, InvalidConfigurationException {
        String bundledHash = hash(bundled);
        if (!Files.exists(target)) {
            write(target, bundled);
            write(hashFile, bundledHash);
            return Outcome.CREATED;
        }

        String current = Files.readString(target, StandardCharsets.UTF_8);
        String currentHash = hash(current);
        String recorded = Files.exists(hashFile) ? Files.readString(hashFile).trim() : "";

        if (currentHash.equals(bundledHash)) {
            write(hashFile, bundledHash);
            return Outcome.UNCHANGED;
        }
        if (currentHash.equals(recorded)) {
            write(target, bundled);
            write(hashFile, bundledHash);
            return Outcome.REPLACED;
        }

        YamlConfiguration live = new YamlConfiguration();
        live.loadFromString(current);
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString(bundled);
        Outcome outcome = Outcome.UNCHANGED;
        if (mergeMissing(live, defaults) > 0) {
            Files.copy(target, target.resolveSibling(target.getFileName() + ".bak"),
                    StandardCopyOption.REPLACE_EXISTING);
            write(target, live.saveToString());
            outcome = Outcome.MERGED;
        }
        write(hashFile, bundledHash);
        return outcome;
    }

    /**
     * Copies every key present in {@code defaults} but absent from {@code live} into
     * {@code live}, together with its comments. Existing values are never touched, and a key is
     * skipped if one of its parents is a plain value in {@code live}.
     *
     * @param live the edited configuration, modified in place
     * @param defaults the bundled defaults
     * @return the number of values (and empty sections) added
     */
    public static int mergeMissing(YamlConfiguration live, YamlConfiguration defaults) {
        int added = 0;
        for (String key : defaults.getKeys(true)) {
            if (live.contains(key, true) || parentIsValue(live, key)) {
                continue;
            }
            ConfigurationSection section = defaults.getConfigurationSection(key);
            if (section != null) {
                live.createSection(key);
                if (section.getKeys(false).isEmpty()) {
                    added++;
                }
            } else {
                live.set(key, defaults.get(key));
                added++;
            }
            live.setComments(key, defaults.getComments(key));
            live.setInlineComments(key, defaults.getInlineComments(key));
        }
        return added;
    }

    private static boolean parentIsValue(YamlConfiguration live, String key) {
        int dot = key.lastIndexOf('.');
        while (dot > 0) {
            String parent = key.substring(0, dot);
            if (live.contains(parent, true) && !live.isConfigurationSection(parent)) {
                return true;
            }
            dot = parent.lastIndexOf('.');
        }
        return false;
    }

    private static void write(Path target, String content) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, content, StandardCharsets.UTF_8);
    }

    private static String hash(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String normalised = text.replace("\r\n", "\n");
            return HexFormat.of().formatHex(digest.digest(normalised.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
