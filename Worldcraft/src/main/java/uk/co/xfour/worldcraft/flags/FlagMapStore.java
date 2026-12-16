package uk.co.xfour.worldcraft.flags;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Remembers which map id shows which country flag.
 *
 * <p>Map renderers are not saved by the server, so this mapping is what allows flag maps to be reused between
 * requests and to get their flag texture back after a restart. Instances are not thread-safe and must only be used
 * from the server thread.</p>
 */
public class FlagMapStore {
    private static final String SECTION = "maps";

    private final File file;
    private final Logger logger;
    private final Map<String, Integer> mapIds = new LinkedHashMap<>();

    /**
     * Creates a store backed by the provided file.
     *
     * @param file   YAML file holding the country code to map id mapping
     * @param logger logger used to report storage problems
     */
    public FlagMapStore(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    /**
     * Loads the mapping from disk, replacing anything held in memory.
     */
    public void load() {
        mapIds.clear();
        if (!file.isFile()) {
            return;
        }
        ConfigurationSection section = YamlConfiguration.loadConfiguration(file).getConfigurationSection(SECTION);
        if (section == null) {
            return;
        }
        for (String code : section.getKeys(false)) {
            if (section.isInt(code)) {
                mapIds.put(code.toLowerCase(Locale.ROOT), section.getInt(code));
            }
        }
    }

    /**
     * Returns the map id used for a country flag.
     *
     * @param code ISO country code
     * @return the map id, or null if no map has been created for the country yet
     */
    public Integer getMapId(String code) {
        return mapIds.get(code.toLowerCase(Locale.ROOT));
    }

    /**
     * Records the map id used for a country flag and saves the mapping to disk.
     *
     * @param code  ISO country code
     * @param mapId id of the map showing the flag
     */
    public void setMapId(String code, int mapId) {
        mapIds.put(code.toLowerCase(Locale.ROOT), mapId);
        save();
    }

    /**
     * Returns all known flag maps.
     *
     * @return a copy of the country code to map id mapping
     */
    public Map<String, Integer> getMapIds() {
        return new LinkedHashMap<>(mapIds);
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        mapIds.forEach((code, mapId) -> yaml.set(SECTION + "." + code, mapId));
        try {
            yaml.save(file);
        } catch (IOException ex) {
            logger.warning("Worldcraft failed to save flag map ids: " + ex.getMessage());
        }
    }
}
