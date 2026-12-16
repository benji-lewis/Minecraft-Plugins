package uk.greenparty.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import uk.greenparty.managers.LeaderboardManager.LeaderboardEntry;

/**
 * Tests for the pure board logic of {@link LeaderboardManager}.
 */
class LeaderboardManagerTest {

    @Test
    void entriesBeyondTheDisplayedTopTenKeepAccumulating() {
        // Regression: boards were trimmed to 10 after every update, so an 11th player was
        // re-created with a count of 1 on each action and could never overtake anyone.
        List<LeaderboardEntry> board = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            for (int n = 0; n < 5; n++) {
                LeaderboardManager.increment(board, "uuid-" + i, "Player" + i, 1);
            }
        }
        for (int n = 0; n < 6; n++) {
            LeaderboardManager.increment(board, "uuid-late", "Latecomer", 1);
        }

        assertEquals(11, board.size());
        assertEquals("Latecomer", board.get(0).name);
        assertEquals(6, board.get(0).value);
    }

    @Test
    void boardIsSortedHighestFirstAndNamesAreRefreshed() {
        List<LeaderboardEntry> board = new ArrayList<>();
        LeaderboardManager.increment(board, "a", "Alice", 2);
        LeaderboardManager.increment(board, "b", "Bob", 7);
        LeaderboardManager.increment(board, "a", "AliceRenamed", 1);

        assertEquals(2, board.size(), "the same uuid must not create a second entry");
        assertEquals("Bob", board.get(0).name);
        assertEquals("AliceRenamed", board.get(1).name);
        assertEquals(3, board.get(1).value);
    }

    @Test
    void topReturnsAtMostTheRequestedNumberOfEntries() {
        List<LeaderboardEntry> board = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            LeaderboardManager.increment(board, "u" + i, "P" + i, i);
        }
        List<LeaderboardEntry> top = LeaderboardManager.top(board, 3);
        assertEquals(3, top.size());
        assertEquals(4, top.get(0).value);
        assertEquals(2, top.get(2).value);
        assertEquals(4, LeaderboardManager.top(board, 10).size());
        assertEquals(0, LeaderboardManager.top(board, -1).size());
    }
}
