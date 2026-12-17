package uk.co.xfour.worldcraft.flags;

import org.bukkit.plugin.java.JavaPlugin;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles loading and caching of flag textures for map rendering.
 */
public class FlagTextureService {
    /**
     * Defines how flag textures should be produced.
     */
    public enum TextureMode {
        DOWNLOAD,
        PROCEDURAL,
        HYBRID
    }

    private final JavaPlugin plugin;
    private final String urlTemplate;
    private final Duration cacheTtl;
    private final TextureMode textureMode;
    private final ProceduralFlagGenerator proceduralFlagGenerator;
    private final Map<String, Object> codeLocks = new ConcurrentHashMap<>();

    /**
     * Creates a new service for loading flag textures.
     *
     * @param plugin      owning plugin instance
     * @param urlTemplate URL template for flag images
     * @param cacheTtl    cache duration for flag images
     * @param textureMode strategy for producing flag textures
     */
    public FlagTextureService(JavaPlugin plugin, String urlTemplate, Duration cacheTtl, TextureMode textureMode) {
        this.plugin = plugin;
        this.urlTemplate = urlTemplate;
        this.cacheTtl = cacheTtl;
        this.textureMode = textureMode;
        this.proceduralFlagGenerator = new ProceduralFlagGenerator();
    }

    /**
     * Loads a flag image for the provided country code.
     *
     * <p>Unless the mode is {@link TextureMode#PROCEDURAL}, sources are tried in this order: a fresh cached
     * download, a new download, an expired cached download, and (in {@link TextureMode#HYBRID} mode only) a
     * procedurally generated flag. If none is available a placeholder image is returned. This method blocks on
     * network and disk access and must not be called from the server thread.</p>
     *
     * @param code ISO country code
     * @return 128x128 buffered image ready for map rendering
     */
    public BufferedImage loadFlagImage(String code) {
        String key = code.toLowerCase(Locale.ROOT);
        if (textureMode == TextureMode.PROCEDURAL) {
            return resizeToMap(proceduralFlagGenerator.generate(key));
        }
        BufferedImage source;
        // One load per country at a time, so concurrent requests never read a half-written cache file.
        synchronized (codeLocks.computeIfAbsent(key, ignored -> new Object())) {
            Path cachePath = getCachePath(key);
            boolean cached = Files.exists(cachePath);
            source = cached && !isCacheExpired(cachePath) ? readFromCache(key) : null;
            if (source == null) {
                source = downloadFlagImage(key);
            }
            if (source == null && cached) {
                source = readFromCache(key);
            }
        }
        if (source == null && textureMode == TextureMode.HYBRID) {
            source = proceduralFlagGenerator.generate(key);
        }
        return source == null ? createFallbackImage() : resizeToMap(source);
    }

    private BufferedImage readFromCache(String code) {
        try {
            return ImageIO.read(getCachePath(code).toFile());
        } catch (IOException ex) {
            plugin.getLogger().warning("Worldcraft failed to read cached flag for " + code + ": " + ex.getMessage());
            return null;
        }
    }

    private BufferedImage downloadFlagImage(String code) {
        String url = urlTemplate.replace("{code}", code);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            try (InputStream inputStream = connection.getInputStream()) {
                BufferedImage image = ImageIO.read(inputStream);
                if (image != null) {
                    Path cachePath = getCachePath(code);
                    Files.createDirectories(cachePath.getParent());
                    ImageIO.write(image, "png", cachePath.toFile());
                }
                return image;
            }
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().warning("Worldcraft failed to download flag for " + code + ": " + ex.getMessage());
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private BufferedImage resizeToMap(BufferedImage source) {
        BufferedImage scaled = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(source, 0, 0, 128, 128, null);
        graphics.dispose();
        return scaled;
    }

    private BufferedImage createFallbackImage() {
        BufferedImage fallback = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = fallback.createGraphics();
        graphics.setColor(Color.DARK_GRAY);
        graphics.fillRect(0, 0, 128, 128);
        graphics.setColor(Color.RED);
        graphics.drawLine(0, 0, 127, 127);
        graphics.drawLine(0, 127, 127, 0);
        graphics.dispose();
        return fallback;
    }

    private Path getCachePath(String code) {
        return plugin.getDataFolder().toPath().resolve("flags").resolve(code + ".png");
    }

    private boolean isCacheExpired(Path cachePath) {
        try {
            FileTime lastModified = Files.getLastModifiedTime(cachePath);
            Instant expiry = lastModified.toInstant().plus(cacheTtl);
            return Instant.now().isAfter(expiry);
        } catch (IOException ex) {
            return true;
        }
    }
}
