package uk.greenparty.structures;

import uk.greenparty.structures.StructureBlueprint.Spot;

import java.util.List;
import java.util.Map;

/**
 * The catalogue of landmark buildings, plus the spot tables of the previous building layout
 * for servers that have not rebuilt their structures yet.
 */
public final class StructureBlueprints {

    private static final List<StructureBlueprint> ALL = List.of(
        new CouncilChamberBlueprint(), new CompostPlantBlueprint(), new TreeFarmBlueprint(),
        new RecyclingCentreBlueprint());

    /**
     * The size, entrance and spots of a building as it was laid out before the blueprints.
     *
     * @param radiusX  reach east and west of the centre
     * @param radiusZ  reach north and south of the centre
     * @param entrance the name of the entrance spot
     * @param spots    the spots of the old layout
     */
    public record LegacyLayout(int radiusX, int radiusZ, String entrance, List<Spot> spots) {
    }

    private static final Map<String, LegacyLayout> LEGACY = Map.of(
        "council_chamber", new LegacyLayout(9, 9, "council_entrance", List.of(
            legacy("council_entrance", 0, 1, 12), legacy("council_chamber", 0, 1, 5),
            legacy("chamber_presider", 0, 2, 1), legacy("chamber_seat_1", 3, 2, -4),
            legacy("chamber_seat_2", -3, 2, -4), legacy("chamber_seat_3", 4, 2, 3),
            legacy("chamber_seat_4", -4, 2, 3), legacy("chamber_seat_5", 4, 2, -3),
            legacy("chamber_seat_6", -4, 2, -3))),
        "tree_farm", new LegacyLayout(10, 10, "tree_farm_entrance", List.of(
            legacy("tree_farm_entrance", 0, 1, -12), legacy("tree_farm", 2, 2, 0),
            legacy("tree_farm_centre", 2, 2, 0), legacy("tree_farm_oak", -5, 2, 0),
            legacy("tree_farm_birch", 5, 2, 0))),
        "compost_plant", new LegacyLayout(8, 6, "compost_entrance", List.of(
            legacy("compost_entrance", 0, 1, -9), legacy("compost_processing", 0, 1, -2))),
        "recycling_centre", new LegacyLayout(8, 7, "recycling_entrance", List.of(
            legacy("recycling_entrance", 1, 1, -10), legacy("recycling_centre", 4, 2, 0))));

    private StructureBlueprints() {
    }

    private static Spot legacy(String name, int dx, int dy, int dz) {
        return new Spot(name, dx, dy, dz, "previous layout");
    }

    /**
     * Returns every building, in the order they are built.
     *
     * @return the blueprints
     */
    public static List<StructureBlueprint> all() {
        return ALL;
    }

    /**
     * Looks up a building by id.
     *
     * @param id the structure id
     * @return the blueprint, or {@code null} if there is no such building
     */
    public static StructureBlueprint byId(String id) {
        for (StructureBlueprint blueprint : ALL) {
            if (blueprint.id().equals(id)) {
                return blueprint;
            }
        }
        return null;
    }

    /**
     * Returns the layout a building had before the blueprints, for structures that were built
     * by an older version of the plugin and have not been rebuilt.
     *
     * @param id the structure id
     * @return the old layout, or {@code null} if there is no such building
     */
    public static LegacyLayout legacyLayout(String id) {
        return LEGACY.get(id);
    }
}
