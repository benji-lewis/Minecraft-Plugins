package uk.co.xfour.worldcraft.flags;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Registry that loads ISO country codes and names for Worldcraft.
 */
public class CountryRegistry {
    private static final Pattern COUNTRY_PATTERN = Pattern.compile("\\\"([a-z]{2})\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");

    private final JavaPlugin plugin;
    private final String sourceUrl;
    private final Duration cacheTtl;
    // Replaced as a whole after each load so the server thread can read while an async load is running.
    private volatile Map<String, String> codeToName = Map.of();
    private volatile Map<String, String> normalizedNameToCode = Map.of();

    /**
     * Creates a new registry that loads country data from the provided URL.
     *
     * @param plugin    owning plugin instance
     * @param sourceUrl URL for the ISO country code list
     * @param cacheTtl  cache duration for the country list
     */
    public CountryRegistry(JavaPlugin plugin, String sourceUrl, Duration cacheTtl) {
        this.plugin = plugin;
        this.sourceUrl = sourceUrl;
        this.cacheTtl = cacheTtl;
    }

    /**
     * Loads the country list, refreshing the cache if needed.
     *
     * <p>A downloaded list is only accepted (and cached) if it contains at least one country; otherwise the
     * previously cached list is used. This method blocks on network and disk access and must not be called from
     * the server thread.</p>
     *
     * @return result describing the load operation
     */
    public synchronized CountryLoadResult loadCountries() {
        Path cachePath = plugin.getDataFolder().toPath().resolve("countries.json");
        Map<String, String> countries = Map.of();
        if (isCacheExpired(cachePath)) {
            try {
                String json = downloadCountryJson();
                countries = parseCountries(json);
                if (countries.isEmpty()) {
                    plugin.getLogger().warning("Worldcraft country list from " + sourceUrl
                            + " contained no countries; keeping the cached list.");
                } else {
                    Files.createDirectories(cachePath.getParent());
                    Files.writeString(cachePath, json, StandardCharsets.UTF_8);
                }
            } catch (IOException | RuntimeException ex) {
                plugin.getLogger().warning("Worldcraft failed to refresh country list: " + ex.getMessage());
            }
        }
        if (countries.isEmpty()) {
            try {
                countries = parseCountries(Files.readString(cachePath, StandardCharsets.UTF_8));
            } catch (IOException ex) {
                return new CountryLoadResult(false, 0, "No cached country list available.");
            }
        }
        if (countries.isEmpty()) {
            return new CountryLoadResult(false, 0, "The cached country list contains no countries.");
        }
        setCountries(countries);
        return new CountryLoadResult(true, countries.size(), "Loaded " + countries.size() + " countries.");
    }

    /**
     * Looks up a country by name or two-letter ISO code.
     *
     * @param query input name or code
     * @return matching country info, if present
     */
    public Optional<CountryInfo> findCountry(String query) {
        if (query == null || query.isBlank()) {
            return Optional.empty();
        }
        Map<String, String> names = codeToName;
        String trimmed = query.trim();
        String code = trimmed.toLowerCase(Locale.ROOT);
        if (!names.containsKey(code)) {
            code = normalizedNameToCode.get(normalize(trimmed));
        }
        String name = code == null ? null : names.get(code);
        return name == null ? Optional.empty() : Optional.of(new CountryInfo(code, name));
    }

    /**
     * Returns the list of known country names.
     *
     * @return immutable list of country names
     */
    public List<String> getCountryNames() {
        List<String> names = new ArrayList<>(codeToName.values());
        Collections.sort(names);
        return Collections.unmodifiableList(names);
    }

    private boolean isCacheExpired(Path cachePath) {
        if (!Files.exists(cachePath)) {
            return true;
        }
        try {
            FileTime lastModified = Files.getLastModifiedTime(cachePath);
            Instant expiry = lastModified.toInstant().plus(cacheTtl);
            return Instant.now().isAfter(expiry);
        } catch (IOException ex) {
            return true;
        }
    }

    private String downloadCountryJson() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(sourceUrl).openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setRequestMethod("GET");
        try (InputStream inputStream = connection.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }

    /**
     * Copies the currently known countries from another registry, so lookups keep working while this registry
     * loads its own list.
     *
     * @param other registry to copy from
     */
    public void copyCountriesFrom(CountryRegistry other) {
        this.normalizedNameToCode = other.normalizedNameToCode;
        this.codeToName = other.codeToName;
    }

    /**
     * Replaces the known countries.
     *
     * @param countries mapping of lower-case ISO code to display name
     */
    void setCountries(Map<String, String> countries) {
        Map<String, String> byName = new LinkedHashMap<>();
        countries.forEach((code, name) -> byName.put(normalize(name), code));
        this.normalizedNameToCode = Map.copyOf(byName);
        this.codeToName = Map.copyOf(countries);
    }

    /**
     * Extracts two-letter country codes and names from a flat JSON object such as
     * {@code {"gb": "United Kingdom", "fr": "France"}}. Entries whose key is not a two-letter code (for example
     * regional codes like {@code gb-eng}) are ignored.
     *
     * @param json JSON document
     * @return mapping of lower-case ISO code to display name, in document order
     */
    public static Map<String, String> parseCountries(String json) {
        Map<String, String> countries = new LinkedHashMap<>();
        if (json == null) {
            return countries;
        }
        Matcher matcher = COUNTRY_PATTERN.matcher(json);
        while (matcher.find()) {
            String name = matcher.group(2).trim();
            if (!name.isEmpty()) {
                countries.put(matcher.group(1), name);
            }
        }
        return countries;
    }

    /**
     * Normalises a country name for lookups: accents are removed, case is ignored and anything that is not a
     * letter or digit is dropped, so {@code "Cote d'Ivoire"} matches {@code "Côte d'Ivoire"}.
     *
     * @param input name typed by a player or read from the country list
     * @return normalised lookup key
     */
    public static String normalize(String input) {
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return decomposed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /**
     * Builds tab-completion suggestions for a country name that may span several command arguments.
     *
     * <p>The server replaces only the last argument with a suggestion, so each suggestion is the part of the
     * country name starting at the argument currently being typed.</p>
     *
     * @param names known country names
     * @param args  the arguments typed so far for the country name; the last one is being completed
     * @param limit maximum number of suggestions
     * @return suggestions for the last argument
     */
    public static List<String> completeCountryName(List<String> names, String[] args, int limit) {
        List<String> suggestions = new ArrayList<>();
        if (args.length == 0) {
            return suggestions;
        }
        String typed = String.join(" ", args).toLowerCase(Locale.ROOT);
        int lastArgumentStart = typed.length() - args[args.length - 1].length();
        for (String name : names) {
            if (suggestions.size() >= limit) {
                break;
            }
            if (name.toLowerCase(Locale.ROOT).startsWith(typed) && name.length() >= lastArgumentStart) {
                suggestions.add(name.substring(lastArgumentStart));
            }
        }
        return suggestions;
    }
}
