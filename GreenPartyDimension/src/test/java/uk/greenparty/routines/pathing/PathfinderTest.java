package uk.greenparty.routines.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Pathfinder} against small hand-built block worlds.
 */
class PathfinderTest {

    /** A block world made of solid cells; everything else is air. */
    private static final class FakeGrid implements WalkGrid {
        private final Set<PathNode> solid = new HashSet<>();

        FakeGrid fill(int x1, int y1, int z1, int x2, int y2, int z2) {
            for (int x = x1; x <= x2; x++) {
                for (int y = y1; y <= y2; y++) {
                    for (int z = z1; z <= z2; z++) {
                        solid.add(new PathNode(x, y, z));
                    }
                }
            }
            return this;
        }

        FakeGrid clear(int x, int y, int z) {
            solid.remove(new PathNode(x, y, z));
            return this;
        }

        @Override
        public boolean canStandAt(int x, int y, int z) {
            return isBlocked(x, y - 1, z) && !isBlocked(x, y, z) && !isBlocked(x, y + 1, z);
        }

        @Override
        public boolean isBlocked(int x, int y, int z) {
            return solid.contains(new PathNode(x, y, z));
        }
    }

    /** A flat floor at y=0 (stand at y=1) from -20 to 20 in both directions. */
    private static FakeGrid plain() {
        return new FakeGrid().fill(-20, 0, -20, 20, 0, 20);
    }

    private static void assertWalkable(FakeGrid grid, PathNode start, PathResult result) {
        PathNode previous = start;
        for (PathNode node : result.nodes()) {
            assertTrue(grid.canStandAt(node.x(), node.y(), node.z()), "not standable: " + node);
            assertTrue(Math.abs(node.x() - previous.x()) <= 1 && Math.abs(node.z() - previous.z()) <= 1,
                "jumped from " + previous + " to " + node);
            assertTrue(node.y() - previous.y() <= 1, "climbed more than one block to " + node);
            assertTrue(previous.y() - node.y() <= Pathfinder.MAX_DROP, "dropped too far to " + node);
            previous = node;
        }
    }

    @Test
    void startEqualToGoalIsAnEmptySuccessfulPath() {
        PathResult result = Pathfinder.find(plain(), new PathNode(0, 1, 0), new PathNode(0, 1, 0), 100);
        assertTrue(result.reachedGoal());
        assertTrue(result.nodes().isEmpty());
        assertFalse(result.isStuck());
    }

    @Test
    void walksStraightAcrossOpenGround() {
        FakeGrid grid = plain();
        PathNode start = new PathNode(0, 1, 0);
        PathResult result = Pathfinder.find(grid, start, new PathNode(6, 1, 0), 1000);
        assertTrue(result.reachedGoal());
        assertEquals(6, result.nodes().size());
        assertEquals(new PathNode(6, 1, 0), result.nodes().get(5));
        assertWalkable(grid, start, result);
    }

    @Test
    void usesDiagonalsOnOpenGround() {
        PathResult result = Pathfinder.find(plain(), new PathNode(0, 1, 0), new PathNode(5, 1, 5), 1000);
        assertTrue(result.reachedGoal());
        assertEquals(5, result.nodes().size());
    }

    @Test
    void goesThroughTheDoorwayOfAWall() {
        // A wall along x=5, three blocks high, with a doorway at z=8.
        FakeGrid grid = plain().fill(5, 1, -20, 5, 3, 20).clear(5, 1, 8).clear(5, 2, 8);
        PathNode start = new PathNode(0, 1, 0);
        PathResult result = Pathfinder.find(grid, start, new PathNode(10, 1, 0), 5000);
        assertTrue(result.reachedGoal());
        assertTrue(result.nodes().contains(new PathNode(5, 1, 8)), "the only way through is the doorway");
        assertWalkable(grid, start, result);
    }

    @Test
    void doesNotCutThroughWallCornersDiagonally() {
        // Two blocks touching at a corner leave no gap a body can pass through diagonally.
        FakeGrid grid = plain().fill(1, 1, 0, 1, 2, 0).fill(0, 1, 1, 0, 2, 1);
        PathNode start = new PathNode(0, 1, 0);
        PathResult result = Pathfinder.find(grid, start, new PathNode(1, 1, 1), 2000);
        assertTrue(result.reachedGoal());
        assertTrue(result.nodes().size() > 1, "must walk round, not squeeze between the two blocks");
        assertWalkable(grid, start, result);
    }

    @Test
    void climbsSingleStepsButNotTwoBlockLedges() {
        // A platform one block up at x>=3 is reachable...
        FakeGrid step = plain().fill(3, 1, -20, 20, 1, 20);
        PathResult up = Pathfinder.find(step, new PathNode(0, 1, 0), new PathNode(6, 2, 0), 2000);
        assertTrue(up.reachedGoal());
        assertWalkable(step, new PathNode(0, 1, 0), up);

        // ...a platform two blocks up is not.
        FakeGrid ledge = plain().fill(3, 1, -20, 20, 2, 20);
        PathResult blocked = Pathfinder.find(ledge, new PathNode(0, 1, 0), new PathNode(6, 3, 0), 5000);
        assertFalse(blocked.reachedGoal());
    }

    @Test
    void needsHeadRoomToStepUp() {
        // A step up at x=3, but a low ceiling over the cell before it.
        FakeGrid grid = plain().fill(3, 1, -20, 20, 1, 20).fill(2, 3, -20, 2, 3, 20);
        PathResult result = Pathfinder.find(grid, new PathNode(0, 1, 0), new PathNode(6, 2, 0), 5000);
        assertFalse(result.reachedGoal());
    }

    @Test
    void dropsDownUpToThreeBlocks() {
        // Start on a plateau three blocks above the plain.
        FakeGrid grid = plain().fill(-20, 1, -20, 0, 3, 20);
        PathNode start = new PathNode(-2, 4, 0);
        PathResult result = Pathfinder.find(grid, start, new PathNode(5, 1, 0), 2000);
        assertTrue(result.reachedGoal());
        assertWalkable(grid, start, result);

        // Four blocks is too far to drop.
        FakeGrid cliff = plain().fill(-20, 1, -20, 0, 4, 20);
        assertFalse(Pathfinder.find(cliff, new PathNode(-2, 5, 0), new PathNode(5, 1, 0), 5000).reachedGoal());
    }

    @Test
    void sealedRoomIsUnreachableButReturnsProgressTowardsIt() {
        // A closed box around the goal.
        FakeGrid grid = plain().fill(8, 1, -2, 12, 3, 2);
        grid.clear(10, 1, 0).clear(10, 2, 0);
        PathNode start = new PathNode(0, 1, 0);
        PathResult result = Pathfinder.find(grid, start, new PathNode(10, 1, 0), 20000);
        assertFalse(result.reachedGoal());
        assertFalse(result.nodes().isEmpty(), "should still walk up to the wall");
        List<PathNode> nodes = result.nodes();
        assertTrue(nodes.get(nodes.size() - 1).distanceTo(new PathNode(10, 1, 0)) < 4);
        assertWalkable(grid, start, result);
    }

    @Test
    void budgetLimitsTheSearchAndStillMakesProgress() {
        PathNode start = new PathNode(-18, 1, 0);
        PathNode goal = new PathNode(18, 1, 0);
        PathResult result = Pathfinder.find(plain(), start, goal, 10);
        assertFalse(result.reachedGoal());
        assertFalse(result.isStuck());
        PathNode end = result.nodes().get(result.nodes().size() - 1);
        assertTrue(end.distanceTo(goal) < start.distanceTo(goal));
    }

    @Test
    void walkerBoxedInIsStuck() {
        FakeGrid grid = plain().fill(-1, 1, -1, 1, 2, 1).clear(0, 1, 0).clear(0, 2, 0);
        PathResult result = Pathfinder.find(grid, new PathNode(0, 1, 0), new PathNode(5, 1, 5), 1000);
        assertTrue(result.isStuck());
    }
}
