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

    @Test
    void legacyNpcNameIsMappedToARealCouncillor() {
        String resolved = RoutineManager.resolveAlias("\u00a72Policy Director Sorrel");
        assertEquals("Policy Officer Sedge", resolved);
        assertTrue(CouncilRoster.NAMES.contains(resolved));
        assertEquals("Treasurer Daisy", RoutineManager.resolveAlias(" Treasurer Daisy "));
    }
}
