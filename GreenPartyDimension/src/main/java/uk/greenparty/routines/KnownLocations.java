package uk.greenparty.routines;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The location names routines and the daily schedule may refer to.
 *
 * <p>The real coordinates are registered in the {@link LocationRegistry} once the structures
 * are built. Until then (or if structures are disabled) the spawn-relative
 * {@link #fallbackOffset fallback offsets} are used, so councillors still have somewhere to
 * go. This is the single copy of that table: the routine engine and the schedule used to
 * carry one each, and they disagreed with where the buildings actually are.</p>
 */
public final class KnownLocations {

    /** Structure centres and the spots inside them, plus the spawn-area debate positions. */
    private static final Map<String, int[]> FALLBACK_OFFSETS = new LinkedHashMap<>();

    static {
        put("spawn", 0, 0);
        put("council_chamber", 5, 3);
        put("council_entrance", 5, 0);
        put("chamber_presider", 3, 3);
        put("chamber_seat_1", 5, 5);
        put("chamber_seat_2", 7, 5);
        put("chamber_seat_3", 5, 7);
        put("chamber_seat_4", 7, 7);
        put("chamber_seat_5", 9, 5);
        put("chamber_seat_6", 9, 7);
        put("compost_processing", 30, 8);
        put("compost_entrance", 30, 5);
        put("tree_farm", -20, 25);
        put("tree_farm_centre", -19, 26);
        put("tree_farm_oak", -20, 23);
        put("tree_farm_birch", -22, 28);
        put("tree_farm_entrance", -20, 20);
        put("recycling_centre", 15, -30);
        put("recycling_entrance", 15, -34);
        // Spots that only exist in the current building designs (layout 3)
        put("chamber_lobby", 5, 0);
        put("chamber_despatch_box", 6, 4);
        put("chamber_gallery", 10, 4);
        put("chamber_gallery_west", 1, 4);
        put("compost_vats", 28, 7);
        put("compost_tanks", 32, 9);
        put("compost_control_desk", 27, 5);
        put("compost_catwalk", 33, 8);
        put("tree_farm_cherry", -22, 23);
        put("tree_farm_spruce", -18, 28);
        put("tree_farm_potting_bench", -24, 25);
        put("tree_farm_nursery", -20, 22);
        put("recycling_bays", 15, -32);
        put("recycling_baler", 18, -30);
        put("recycling_reception", 17, -28);
        put("recycling_loading_dock", 11, -31);
        put("debate_podium_a", -3, 0);
        put("debate_podium_b", 3, 0);
        put("debate_audience_1", 0, 5);
        put("debate_audience_2", -5, 0);
        put("debate_audience_3", 5, 0);
        put("debate_audience_4", 0, -3);
    }

    private KnownLocations() {
    }

    private static void put(String name, int dx, int dz) {
        FALLBACK_OFFSETS.put(name, new int[]{dx, dz});
    }

    /**
     * Normalises a location name the way the registry does.
     *
     * @param name the raw name
     * @return the lower-case, underscore-separated key
     */
    public static String normalise(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    /**
     * Returns every location name that is always available to routines.
     *
     * @return the known names
     */
    public static Set<String> names() {
        return Set.copyOf(FALLBACK_OFFSETS.keySet());
    }

    /**
     * Returns whether a name is one of the built-in locations.
     *
     * @param name the location name; may be {@code null}
     * @return {@code true} if it is known
     */
    public static boolean isKnown(String name) {
        return name != null && FALLBACK_OFFSETS.containsKey(normalise(name));
    }

    /**
     * Returns the spawn-relative stand-in for a location that is not registered yet.
     *
     * @param name the location name
     * @return a two element array {@code {dx, dz}} relative to the world spawn, or
     *         {@code null} for an unknown name
     */
    public static int[] fallbackOffset(String name) {
        if (name == null) {
            return null;
        }
        int[] offset = FALLBACK_OFFSETS.get(normalise(name));
        return offset == null ? null : offset.clone();
    }
}
