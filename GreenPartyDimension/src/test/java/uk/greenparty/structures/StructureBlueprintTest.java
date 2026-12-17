package uk.greenparty.structures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import uk.greenparty.routines.pathing.PathNode;
import uk.greenparty.routines.pathing.PathResult;
import uk.greenparty.routines.pathing.Pathfinder;
import uk.greenparty.structures.StructureBlueprint.Spot;

/**
 * Builds every landmark in memory and checks that councillors can actually use it: every
 * named spot is a place to stand, and can be walked to from the entrance and back.
 */
class StructureBlueprintTest {

    private static final int SEARCH_BUDGET = 60_000;

    /** Spot names that existed before the blueprints; routines and saved files rely on them. */
    private static final List<String> ESTABLISHED_SPOTS = List.of(
        "council_entrance", "council_chamber", "chamber_presider", "chamber_seat_1", "chamber_seat_2",
        "chamber_seat_3", "chamber_seat_4", "chamber_seat_5", "chamber_seat_6",
        "tree_farm_entrance", "tree_farm", "tree_farm_centre", "tree_farm_oak", "tree_farm_birch",
        "compost_entrance", "compost_processing", "recycling_entrance", "recycling_centre");

    private static MemoryCanvas build(StructureBlueprint blueprint) {
        MemoryCanvas canvas = new MemoryCanvas();
        blueprint.build(canvas);
        return canvas;
    }

    private static PathNode node(Spot spot) {
        return new PathNode(spot.dx(), spot.dy(), spot.dz());
    }

    @Test
    void thereAreFourBuildingsWithTheEstablishedIds() {
        List<String> ids = StructureBlueprints.all().stream().map(StructureBlueprint::id).toList();
        assertEquals(List.of("council_chamber", "compost_plant", "tree_farm", "recycling_centre"), ids);
        for (String id : ids) {
            assertNotNull(StructureBlueprints.byId(id));
            assertNotNull(StructureBlueprints.legacyLayout(id), "previous layout of " + id);
        }
    }

    @Test
    void everyEstablishedSpotNameStillExistsExactlyOnce() {
        Set<String> names = new HashSet<>();
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            Set<String> own = new HashSet<>();
            for (Spot spot : blueprint.spots()) {
                assertTrue(own.add(spot.name()), blueprint.id() + " declares " + spot.name() + " twice");
                assertTrue(names.add(spot.name()), spot.name() + " is declared by two buildings");
                assertTrue(spot.name().matches("[a-z0-9_]+"), spot.name());
            }
        }
        for (String name : ESTABLISHED_SPOTS) {
            assertTrue(names.contains(name), "missing spot: " + name);
        }
    }

    @Test
    void previousLayoutsKeepTheirSpotNames() {
        Set<String> names = new HashSet<>();
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            StructureBlueprints.LegacyLayout legacy = StructureBlueprints.legacyLayout(blueprint.id());
            legacy.spots().forEach(spot -> names.add(spot.name()));
            assertTrue(legacy.spots().stream().anyMatch(spot -> spot.name().equals(legacy.entrance())));
            assertEquals(blueprint.entranceSpot(), legacy.entrance());
        }
        assertEquals(new HashSet<>(ESTABLISHED_SPOTS), names);
    }

    @Test
    void buildingsStayInsideTheirDeclaredSite() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            assertTrue(blueprint.radiusX() <= 14 && blueprint.radiusZ() <= 14, blueprint.id() + " is too large");
            int maxX = 0;
            int maxZ = 0;
            int maxY = 0;
            for (Map.Entry<PathNode, Material> block : build(blueprint).blocks().entrySet()) {
                PathNode at = block.getKey();
                assertTrue(at.y() >= 0, blueprint.id() + " digs below the ground at " + at);
                maxX = Math.max(maxX, Math.abs(at.x()));
                maxZ = Math.max(maxZ, Math.abs(at.z()));
                if (block.getValue() != Material.AIR) {
                    maxY = Math.max(maxY, at.y());
                }
            }
            assertEquals(blueprint.radiusX(), maxX, blueprint.id() + " radiusX");
            assertEquals(blueprint.radiusZ(), maxZ, blueprint.id() + " radiusZ");
            assertEquals(blueprint.height(), maxY, blueprint.id() + " height");
        }
    }

    @Test
    void theEntranceIsOnOpenGroundOutsideTheSite() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            Spot entrance = blueprint.spot(blueprint.entranceSpot());
            assertNotNull(entrance, blueprint.id() + " has no entrance spot");
            assertEquals(1, entrance.dy(), "the entrance is at ground level");
            // Beyond the strip that is cleared around the building, so the path can meet it.
            assertTrue(Math.abs(entrance.dx()) > blueprint.radiusX() + 1
                || Math.abs(entrance.dz()) > blueprint.radiusZ() + 1, blueprint.id() + " entrance is inside the site");
        }
    }

    @Test
    void everySpotIsAPlaceToStand() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            MemoryCanvas canvas = build(blueprint);
            for (Spot spot : blueprint.spots()) {
                assertTrue(canvas.canStandAt(spot.dx(), spot.dy(), spot.dz()),
                    blueprint.id() + ": nobody can stand at " + spot.name() + " — below is "
                        + canvas.at(spot.dx(), spot.dy() - 1, spot.dz()) + ", feet in "
                        + canvas.at(spot.dx(), spot.dy(), spot.dz()) + ", head in "
                        + canvas.at(spot.dx(), spot.dy() + 1, spot.dz()));
            }
        }
    }

    @Test
    void everySpotCanBeWalkedToFromTheEntranceAndBack() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            MemoryCanvas canvas = build(blueprint);
            PathNode entrance = node(blueprint.spot(blueprint.entranceSpot()));
            for (Spot spot : blueprint.spots()) {
                PathResult there = Pathfinder.find(canvas, entrance, node(spot), SEARCH_BUDGET);
                assertTrue(there.reachedGoal(), blueprint.id() + ": cannot walk from the entrance to " + spot.name());
                assertStepsAreGentle(blueprint, spot, entrance, there);
                PathResult back = Pathfinder.find(canvas, node(spot), entrance, SEARCH_BUDGET);
                assertTrue(back.reachedGoal(), blueprint.id() + ": cannot walk back from " + spot.name());
                assertStepsAreGentle(blueprint, spot, node(spot), back);
            }
        }
    }

    /** Councillors should walk these routes, not jump off ledges: one block up or down at most. */
    private static void assertStepsAreGentle(StructureBlueprint blueprint, Spot spot, PathNode start,
                                             PathResult path) {
        PathNode previous = start;
        for (PathNode step : path.nodes()) {
            assertTrue(Math.abs(step.y() - previous.y()) <= 1,
                blueprint.id() + ": the way to or from " + spot.name() + " has a drop from " + previous + " to " + step);
            previous = step;
        }
    }

    @Test
    void theEntranceCanBeReachedFromOpenCountry() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            MemoryCanvas canvas = build(blueprint);
            Spot entrance = blueprint.spot(blueprint.entranceSpot());
            // Start well outside, on the far side of the entrance, and off to one side.
            int outX = Integer.signum(entrance.dx()) * 8;
            int outZ = Integer.signum(entrance.dz()) * 8;
            PathNode start = new PathNode(entrance.dx() + outX + (outX == 0 ? 6 : 0), 1,
                entrance.dz() + outZ + (outZ == 0 ? 6 : 0));
            assertTrue(canvas.canStandAt(start.x(), start.y(), start.z()));
            assertTrue(Pathfinder.find(canvas, start, node(entrance), SEARCH_BUDGET).reachedGoal(), blueprint.id());
        }
    }

    @Test
    void doorwaysAreNeverClosedOffByADoorBlock() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            for (Material material : build(blueprint).blocks().values()) {
                String name = material.name();
                assertFalse(name.endsWith("_DOOR") || name.endsWith("_FENCE_GATE") || material == Material.LADDER,
                    blueprint.id() + " uses " + name + ", which councillors cannot get past");
            }
        }
    }

    @Test
    void emittersSitInsideTheSite() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            assertFalse(blueprint.emitters().isEmpty(), blueprint.id() + " has no ambience");
            blueprint.emitters().forEach(emitter -> assertTrue(
                Math.abs(emitter.dx()) <= blueprint.radiusX() && Math.abs(emitter.dz()) <= blueprint.radiusZ()
                    && emitter.dy() >= 1 && emitter.dy() <= blueprint.height(), blueprint.id() + " " + emitter));
        }
    }
}
