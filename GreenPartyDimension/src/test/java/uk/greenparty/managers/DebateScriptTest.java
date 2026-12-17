package uk.greenparty.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for the debate dialogue that {@link DebateManager} turns into routine steps.
 */
class DebateScriptTest {

    @Test
    void speakerIsTheDebaterNamedInTheBracketsAtTheStartOfTheLine() {
        assertTrue(DebateManager.isLineOfA("§2[%A] §7I propose we rename cobblestone!"));
        assertFalse(DebateManager.isLineOfA("§a[%B] §7Absolutely NOT!"));
        // Mentioning the opponent later in the line does not change who is speaking.
        assertFalse(DebateManager.isLineOfA("§a[%B] §7You can't just rename rocks, %A!"));
        assertTrue(DebateManager.isLineOfA("§2[%A] §7That's the whole point of governance, %B!"));
    }

    @Test
    void everyTopicHasATitleAndLinesThatAlternateBetweenTheTwoDebaters() {
        List<String[]> dialogues = DebateManager.dialogues();
        assertTrue(dialogues.size() >= 5, "expected several debate topics");
        for (String[] dialogue : dialogues) {
            assertTrue(dialogue.length >= 4, "a debate needs a few lines");
            assertTrue(DebateManager.isLineOfA(dialogue[0]), "the proposer opens: " + dialogue[0]);
            for (int i = 0; i < dialogue.length; i++) {
                String line = dialogue[i];
                assertTrue(line.contains("[%A]") || line.contains("[%B]"), "no speaker in: " + line);
                assertEquals(i % 2 == 0, DebateManager.isLineOfA(line), "debaters should take turns: " + line);
            }
        }
    }
}
