package uk.greenparty.structures;

import java.util.List;

/**
 * The design of one landmark building: its blocks, the size of its site and the named spots
 * councillors use in and around it.
 *
 * <p>Geometry and spots live in the same class on purpose. They used to be kept in two places
 * and drifted apart, which left councillors being sent into walls and podiums.
 * {@code StructureBlueprintTest} builds every blueprint in memory and proves that each spot can
 * be reached on foot from the entrance.</p>
 */
public abstract class StructureBlueprint {

    /**
     * A named place a councillor can stand.
     *
     * @param name        the location name used by routines
     * @param dx          blocks east of the structure centre
     * @param dy          blocks above the ground block, for the councillor's feet
     * @param dz          blocks south of the structure centre
     * @param description what the place is
     */
    public record Spot(String name, int dx, int dy, int dz, String description) {
    }

    /** The kinds of ambient effect a building can give off. */
    public enum AmbienceKind {
        /** Green composting specks. */
        COMPOST,
        /** Falling blossom or leaves. */
        LEAVES,
        /** A little shimmer. */
        SPARKLE,
        /** Drifting green motes. */
        GROWTH
    }

    /**
     * A point that gives off an ambient effect while players are near.
     *
     * @param kind the effect
     * @param dx   blocks east of the structure centre
     * @param dy   blocks above the ground block
     * @param dz   blocks south of the structure centre
     */
    public record Emitter(AmbienceKind kind, int dx, int dy, int dz) {
    }

    private final String id;
    private final String displayName;
    private final String description;
    private final String configKey;
    private final int defaultOffsetX;
    private final int defaultOffsetZ;
    private final int radiusX;
    private final int radiusZ;
    private final int height;
    private final List<String> assignedNpcs;

    /**
     * Creates a blueprint.
     *
     * @param id             the structure id, for example {@code council_chamber}
     * @param displayName    the coloured name shown to players
     * @param description    a one-line description shown by {@code /structure info}
     * @param configKey      the key under {@code structures.offsets} in {@code config.yml}
     * @param defaultOffsetX default blocks east of the world spawn
     * @param defaultOffsetZ default blocks south of the world spawn
     * @param radiusX        how far the building reaches east and west of its centre
     * @param radiusZ        how far the building reaches north and south of its centre
     * @param height         how far the building reaches above the ground block
     * @param assignedNpcs   councillors associated with the building
     */
    protected StructureBlueprint(String id, String displayName, String description, String configKey,
                                 int defaultOffsetX, int defaultOffsetZ, int radiusX, int radiusZ, int height,
                                 List<String> assignedNpcs) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
        this.configKey = configKey;
        this.defaultOffsetX = defaultOffsetX;
        this.defaultOffsetZ = defaultOffsetZ;
        this.radiusX = radiusX;
        this.radiusZ = radiusZ;
        this.height = height;
        this.assignedNpcs = List.copyOf(assignedNpcs);
    }

    /**
     * Draws the building.
     *
     * @param canvas where to place the blocks
     */
    public abstract void build(BlockCanvas canvas);

    /**
     * Returns the named spots in and around the building.
     *
     * @return the spots, entrance included
     */
    public abstract List<Spot> spots();

    /**
     * Returns the name of the spot on open ground in front of the main door.
     *
     * @return a name that is present in {@link #spots()}
     */
    public abstract String entranceSpot();

    /**
     * Returns the points that give off ambient effects.
     *
     * @return the emitters; empty by default
     */
    public List<Emitter> emitters() {
        return List.of();
    }

    /**
     * Looks up a spot by name.
     *
     * @param name the spot name
     * @return the spot, or {@code null} if this building has none of that name
     */
    public final Spot spot(String name) {
        for (Spot spot : spots()) {
            if (spot.name().equals(name)) {
                return spot;
            }
        }
        return null;
    }

    /** @return the structure id */
    public final String id() {
        return id;
    }

    /** @return the coloured display name */
    public final String displayName() {
        return displayName;
    }

    /** @return the one-line description */
    public final String description() {
        return description;
    }

    /** @return the key under {@code structures.offsets} */
    public final String configKey() {
        return configKey;
    }

    /** @return default blocks east of the world spawn */
    public final int defaultOffsetX() {
        return defaultOffsetX;
    }

    /** @return default blocks south of the world spawn */
    public final int defaultOffsetZ() {
        return defaultOffsetZ;
    }

    /** @return the reach east and west of the centre */
    public final int radiusX() {
        return radiusX;
    }

    /** @return the reach north and south of the centre */
    public final int radiusZ() {
        return radiusZ;
    }

    /** @return the reach above the ground block */
    public final int height() {
        return height;
    }

    /** @return the councillors associated with the building */
    public final List<String> assignedNpcs() {
        return assignedNpcs;
    }
}
