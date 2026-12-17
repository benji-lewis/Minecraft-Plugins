package uk.greenparty.routines.pathing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * A* path search for councillors walking on the block grid.
 *
 * <p>A walker moves between standable cells in the eight horizontal directions. Straight
 * moves may climb one block or drop up to {@value #MAX_DROP} blocks; diagonal moves stay on
 * one level and are refused when they would cut through a wall corner. The search is bounded
 * by a node budget so a single call can never stall the server tick; when the budget runs out
 * the path to the explored cell nearest the goal is returned instead (see {@link PathResult}).</p>
 */
public final class Pathfinder {

    /** The furthest a walker will drop down in one move. */
    public static final int MAX_DROP = 3;

    private static final double DIAGONAL_COST = Math.sqrt(2);
    private static final double VERTICAL_PENALTY = 0.5;

    private static final int[][] DIRECTIONS = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1},
        {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    private Pathfinder() {
    }

    /**
     * Searches for a walking path.
     *
     * @param grid     the world view
     * @param start    the cell the walker stands in; it is not validated, so a walker that
     *                 is slightly out of place can still leave
     * @param goal     the cell to reach
     * @param maxNodes the maximum number of cells to expand before giving up
     * @return the path; never {@code null}
     */
    public static PathResult find(WalkGrid grid, PathNode start, PathNode goal, int maxNodes) {
        if (start.equals(goal)) {
            return new PathResult(List.of(), true);
        }

        Map<PathNode, PathNode> cameFrom = new HashMap<>();
        Map<PathNode, Double> costSoFar = new HashMap<>();
        PriorityQueue<Scored> open = new PriorityQueue<>();

        costSoFar.put(start, 0.0);
        open.add(new Scored(start, heuristic(start, goal), 0.0));

        PathNode closest = start;
        double closestDistance = heuristic(start, goal);
        int expanded = 0;

        while (!open.isEmpty() && expanded < maxNodes) {
            Scored current = open.poll();
            PathNode node = current.node;
            if (current.cost > costSoFar.getOrDefault(node, Double.MAX_VALUE)) {
                continue; // a cheaper route to this cell was found after it was queued
            }
            if (node.equals(goal)) {
                return new PathResult(rebuild(cameFrom, start, goal), true);
            }
            expanded++;

            double distance = heuristic(node, goal);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = node;
            }

            for (int[] direction : DIRECTIONS) {
                PathNode next = step(grid, node, direction[0], direction[1]);
                if (next == null) {
                    continue;
                }
                double moveCost = (direction[0] != 0 && direction[1] != 0) ? DIAGONAL_COST : 1.0;
                moveCost += Math.abs(next.y() - node.y()) * VERTICAL_PENALTY;
                double newCost = current.cost + moveCost;
                if (newCost < costSoFar.getOrDefault(next, Double.MAX_VALUE)) {
                    costSoFar.put(next, newCost);
                    cameFrom.put(next, node);
                    open.add(new Scored(next, newCost + heuristic(next, goal), newCost));
                }
            }
        }

        return new PathResult(rebuild(cameFrom, start, closest), false);
    }

    /**
     * Works out where a walker ends up when moving one cell in a direction.
     *
     * @return the destination cell, or {@code null} if the move is not possible
     */
    private static PathNode step(WalkGrid grid, PathNode from, int dx, int dz) {
        int nx = from.x() + dx;
        int nz = from.z() + dz;
        int y = from.y();

        if (dx != 0 && dz != 0) {
            // Diagonal: same level only, and both neighbouring cells must leave room for the body.
            if (!grid.canStandAt(nx, y, nz)) return null;
            if (grid.isBlocked(nx, y, from.z()) || grid.isBlocked(nx, y + 1, from.z())) return null;
            if (grid.isBlocked(from.x(), y, nz) || grid.isBlocked(from.x(), y + 1, nz)) return null;
            return new PathNode(nx, y, nz);
        }

        if (grid.canStandAt(nx, y, nz)) {
            return new PathNode(nx, y, nz);
        }
        // Step up one block: needs head room above the current cell.
        if (grid.canStandAt(nx, y + 1, nz) && !grid.isBlocked(from.x(), y + 2, from.z())) {
            return new PathNode(nx, y + 1, nz);
        }
        // Drop down: the column walked off must be clear all the way to the landing cell.
        if (grid.isBlocked(nx, y, nz) || grid.isBlocked(nx, y + 1, nz)) {
            return null;
        }
        for (int drop = 1; drop <= MAX_DROP; drop++) {
            int landingY = y - drop;
            if (grid.canStandAt(nx, landingY, nz)) {
                return new PathNode(nx, landingY, nz);
            }
            if (grid.isBlocked(nx, landingY, nz)) {
                return null;
            }
        }
        return null;
    }

    /** Octile distance on the horizontal plane plus the height difference. */
    private static double heuristic(PathNode a, PathNode b) {
        int dx = Math.abs(a.x() - b.x());
        int dz = Math.abs(a.z() - b.z());
        int dy = Math.abs(a.y() - b.y());
        return Math.max(dx, dz) + (DIAGONAL_COST - 1) * Math.min(dx, dz) + dy * VERTICAL_PENALTY;
    }

    private static List<PathNode> rebuild(Map<PathNode, PathNode> cameFrom, PathNode start, PathNode end) {
        List<PathNode> path = new ArrayList<>();
        PathNode node = end;
        while (node != null && !node.equals(start)) {
            path.add(node);
            node = cameFrom.get(node);
        }
        Collections.reverse(path);
        return path;
    }

    /** A queued cell with its priority ({@code score}) and the path cost at queue time. */
    private record Scored(PathNode node, double score, double cost) implements Comparable<Scored> {
        @Override
        public int compareTo(Scored other) {
            return Double.compare(score, other.score);
        }
    }
}
