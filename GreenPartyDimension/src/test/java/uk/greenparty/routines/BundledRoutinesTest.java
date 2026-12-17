package uk.greenparty.routines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import uk.greenparty.managers.CouncilRoster;

/**
 * Checks the bundled {@code routines.yml} against the councillors that actually exist.
 */
class BundledRoutinesTest {

    private static final Pattern NPC_REFERENCE =
        Pattern.compile("^\\s*(?:-\\s*)?(?:npc|speaker|face_target|target_npc)\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern LIST_ITEM = Pattern.compile("^\\s*-\\s*\"([^\"]+)\"\\s*(?:#.*)?$");

    private static List<String> readRoutines() throws IOException {
        InputStream in = BundledRoutinesTest.class.getResourceAsStream("/routines.yml");
        assertNotNull(in, "routines.yml must be on the classpath");
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }

    @Test
    void thereAreThirteenUniquelyNamedCouncillors() {
        List<String> names = CouncilRoster.NAMES;
        assertEquals(13, names.size());
        assertEquals(names.size(), Set.copyOf(names).size(), "names are used as map keys and must be unique");
        for (String name : names) {
            assertFalse(name.contains("\u00a7"), "names must be colour-stripped: " + name);
        }
    }

    @Test
    void everyNpcReferencedByARoutineExists() throws IOException {
        List<String> councillors = CouncilRoster.NAMES;
        Set<String> unknown = new TreeSet<>();
        int references = 0;
        boolean inRequiredNpcs = false;

        for (String line : readRoutines()) {
            if (line.trim().startsWith("#")) {
                continue;
            }
            if (line.trim().startsWith("required_npcs:")) {
                inRequiredNpcs = true;
                continue;
            }
            if (inRequiredNpcs) {
                Matcher item = LIST_ITEM.matcher(line);
                if (item.matches()) {
                    references++;
                    if (!councillors.contains(item.group(1))) {
                        unknown.add(item.group(1));
                    }
                    continue;
                }
                inRequiredNpcs = false;
            }
            Matcher reference = NPC_REFERENCE.matcher(line);
            if (reference.find()) {
                if (reference.group(1).matches("[a-z0-9_]+")) {
                    continue; // face_target may also name a registered location (snake_case)
                }
                references++;
                if (!councillors.contains(reference.group(1))) {
                    unknown.add(reference.group(1));
                }
            }
        }

        assertTrue(references > 20, "expected to find NPC references, found " + references);
        assertTrue(unknown.isEmpty(), "routines.yml references NPCs that are never spawned: " + unknown);
    }

    private static List<String> valuesOf(String key) throws IOException {
        Pattern pattern = Pattern.compile("^\\s*(?:-\\s*)?" + key + "\\s*:\\s*\"?([^\"#]+?)\"?\\s*(?:#.*)?$");
        List<String> values = new ArrayList<>();
        for (String line : readRoutines()) {
            if (line.trim().startsWith("#")) {
                continue;
            }
            Matcher matcher = pattern.matcher(line);
            if (matcher.matches()) {
                values.add(matcher.group(1).trim());
            }
        }
        return values;
    }

    private static Set<String> routineNames() throws IOException {
        Set<String> names = new TreeSet<>();
        Pattern header = Pattern.compile("^  ([a-z0-9_]+):\\s*$");
        for (String line : readRoutines()) {
            Matcher matcher = header.matcher(line);
            if (matcher.matches()) {
                names.add(matcher.group(1));
            }
        }
        return names;
    }

    @Test
    void everyMoveTargetIsAKnownLocation() throws IOException {
        List<String> locations = valuesOf("location");
        assertTrue(locations.size() > 20, "expected MOVE_TO steps, found " + locations.size());
        Set<String> unknown = new TreeSet<>();
        for (String location : locations) {
            if (!KnownLocations.isKnown(location) && !location.matches("-?[\\d.]+,-?[\\d.]+,-?[\\d.]+")) {
                unknown.add(location);
            }
        }
        assertTrue(unknown.isEmpty(), "routines.yml walks councillors to unknown locations: " + unknown);
    }

    @Test
    void everyLocationFaceTargetIsAKnownLocation() throws IOException {
        Set<String> unknown = new TreeSet<>();
        for (String target : valuesOf("face_target")) {
            if (target.matches("[a-z0-9_]+") && !KnownLocations.isKnown(target)) {
                unknown.add(target);
            }
        }
        assertTrue(unknown.isEmpty(), "routines.yml faces councillors towards unknown locations: " + unknown);
    }

    @Test
    void everyConditionIsUnderstoodAndEveryConditionalSkipsSomething() throws IOException {
        List<String> conditions = valuesOf("condition");
        boolean inConditions = false;
        for (String line : readRoutines()) {
            if (line.trim().startsWith("conditions:")) {
                inConditions = true;
                continue;
            }
            if (inConditions) {
                Matcher item = LIST_ITEM.matcher(line);
                if (item.matches()) {
                    conditions.add(item.group(1));
                    continue;
                }
                inConditions = false;
            }
        }
        assertFalse(conditions.isEmpty(), "expected at least one condition in routines.yml");
        for (String condition : conditions) {
            assertTrue(RoutineConditions.isKnown(condition), "unknown condition: " + condition);
        }
        for (String skip : valuesOf("skip_steps")) {
            assertTrue(Integer.parseInt(skip) > 0, "a CONDITIONAL with skip_steps " + skip + " does nothing");
        }
    }

    @Test
    void chainedRoutinesExistAndTheDirectorHasSomethingToChooseFrom() throws IOException {
        Set<String> names = routineNames();
        for (String chained : valuesOf("routine_name")) {
            assertTrue(names.contains(chained), "CHAIN_ROUTINE points at a routine that does not exist: " + chained);
        }
        long autoScheduled = valuesOf("weight").stream().filter(weight -> Integer.parseInt(weight) > 0).count();
        assertTrue(autoScheduled >= 4, "expected several auto-scheduled routines, found " + autoScheduled);
        assertEquals(names.size(), valuesOf("weight").size(), "every routine should state its weight");
    }

    @Test
    void scheduleZonesAndStructureSpotsAreKnownLocations() {
        for (String name : List.of("spawn", "council_chamber", "compost_processing", "tree_farm",
                "recycling_centre", "council_entrance", "compost_entrance", "tree_farm_entrance",
                "recycling_entrance", "chamber_presider", "chamber_seat_6", "debate_audience_4")) {
            assertTrue(KnownLocations.isKnown(name), name);
            assertEquals(2, KnownLocations.fallbackOffset(name).length);
        }
        assertTrue(KnownLocations.isKnown("Council Chamber"), "names are normalised like the registry does");
        assertFalse(KnownLocations.isKnown("the_moon"));
        assertFalse(KnownLocations.isKnown(null));
    }

    @Test
    void everySpotABuildingDeclaresIsALocationRoutinesMayUse() {
        for (uk.greenparty.structures.StructureBlueprint blueprint : uk.greenparty.structures.StructureBlueprints.all()) {
            blueprint.spots().forEach(spot -> assertTrue(KnownLocations.isKnown(spot.name()),
                blueprint.id() + " declares " + spot.name() + ", which is missing from KnownLocations"));
        }
    }

    @Test
    void legacyNpcNameIsMappedToARealCouncillor() {
        String resolved = RoutineManager.resolveAlias("\u00a72Policy Director Sorrel");
        assertEquals("Policy Officer Sedge", resolved);
        assertTrue(CouncilRoster.NAMES.contains(resolved));
        assertEquals("Treasurer Daisy", RoutineManager.resolveAlias(" Treasurer Daisy "));
    }
}
