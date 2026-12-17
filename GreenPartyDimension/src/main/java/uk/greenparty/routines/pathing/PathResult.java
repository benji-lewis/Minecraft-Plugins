package uk.greenparty.routines.pathing;

import java.util.List;

/**
 * The outcome of a {@link Pathfinder} search.
 *
 * <p>When the goal could not be reached within the search budget (it is too far away or
 * walled off) the result still carries the path to the explored cell closest to the goal, so
 * a walker can make progress and search again from there.</p>
 *
 * @param nodes       the cells to walk through in order, excluding the start cell; empty if
 *                    no step towards the goal was found
 * @param reachedGoal whether the last node is the goal itself
 */
public record PathResult(List<PathNode> nodes, boolean reachedGoal) {

    /**
     * Creates a result with an immutable copy of the node list.
     *
     * @param nodes       the path cells
     * @param reachedGoal whether the path ends at the goal
     */
    public PathResult {
        nodes = List.copyOf(nodes);
    }

    /**
     * Returns whether the search found no usable step at all.
     *
     * @return {@code true} if the path is empty and the goal was not reached
     */
    public boolean isStuck() {
        return nodes.isEmpty() && !reachedGoal;
    }
}
