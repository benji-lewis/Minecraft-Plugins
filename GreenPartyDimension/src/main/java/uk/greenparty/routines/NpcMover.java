package uk.greenparty.routines;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import uk.greenparty.routines.pathing.PathNode;
import uk.greenparty.routines.pathing.PathResult;
import uk.greenparty.routines.pathing.Pathfinder;
import uk.greenparty.routines.pathing.WorldWalkGrid;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Walks councillors to a destination along a path found by {@link Pathfinder}.
 *
 * <p>Councillors are villagers with their AI switched off (so they never wander, trade or
 * sleep), which means the server will not move them for us. The mover therefore plans a route
 * over the block grid (around walls, through doorways, up and down single steps) and advances
 * each councillor a little along it every tick. It is shared by the routine engine and the
 * daily schedule so both walk the same way.</p>
 *
 * <p>A walk always ends: if no route exists, the destination is out of the loaded area or the
 * walk takes far longer than it should, the councillor is placed at the destination directly
 * (when its chunk is loaded) so a performance can carry on.</p>
 */
public final class NpcMover {

    /** Cells a single path search may expand; keeps one search well under a millisecond or two. */
    static final int SEARCH_BUDGET = 3000;

    /** Path searches allowed per server tick across all councillors. */
    static final int SEARCHES_PER_TICK = 2;

    /** Failed or fruitless searches after which a councillor is placed at the destination. */
    static final int MAX_FAILED_PLANS = 3;

    private final Logger log;
    private final Map<UUID, Walk> walks = new HashMap<>();

    /**
     * Creates a mover.
     *
     * @param log the logger for diagnostics
     */
    public NpcMover(Logger log) {
        this.log = log;
    }

    /**
     * Starts (or redirects) a walk.
     *
     * @param npc           the councillor to move
     * @param target        the destination; snapped to the nearest standable cell
     * @param blocksPerTick walking speed in blocks per server tick
     */
    public void walkTo(Entity npc, Location target, double blocksPerTick) {
        if (npc == null || target == null || target.getWorld() == null) return;
        if (npc.getWorld() != target.getWorld()) return;

        double speed = (blocksPerTick > 0 && blocksPerTick <= 1.0) ? blocksPerTick : RoutineManager.WALK_SPEED;
        Location from = npc.getLocation();
        double distance = MovementMath.horizontalDistance(from.getX(), from.getZ(), target.getX(), target.getZ());
        // Generous allowance: twice the straight-line time plus ten seconds for detours.
        long timeout = (long) Math.ceil(distance / speed * 2) + 200;
        walks.put(npc.getUniqueId(), new Walk(target.clone(), speed, timeout));
    }

    /**
     * Returns whether a councillor is still on its way.
     *
     * @param npcId the entity UUID
     * @return {@code true} while a walk is in progress
     */
    public boolean isMoving(UUID npcId) {
        return walks.containsKey(npcId);
    }

    /**
     * Stops a councillor where it is.
     *
     * @param npcId the entity UUID
     */
    public void cancel(UUID npcId) {
        walks.remove(npcId);
    }

    /**
     * Ends a walk immediately by placing the councillor at its destination.
     *
     * @param npcId the entity UUID
     */
    public void finishNow(UUID npcId) {
        Walk walk = walks.remove(npcId);
        Entity npc = Bukkit.getEntity(npcId);
        if (walk != null && npc != null) {
            placeAtTarget(npc, walk);
        }
    }

    /** Stops every walk. */
    public void clear() {
        walks.clear();
    }

    /**
     * Returns how many councillors are currently walking.
     *
     * @return the number of active walks
     */
    public int activeWalks() {
        return walks.size();
    }

    /** Advances every walk by one server tick. */
    public void tick() {
        int searches = 0;
        Iterator<Map.Entry<UUID, Walk>> it = walks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Walk> entry = it.next();
            Walk walk = entry.getValue();
            Entity npc = Bukkit.getEntity(entry.getKey());
            if (npc == null || !npc.isValid() || npc.getWorld() != walk.target.getWorld()) {
                it.remove();
                continue;
            }

            if (++walk.ticks > walk.timeoutTicks) {
                placeAtTarget(npc, walk);
                it.remove();
                continue;
            }

            if (walk.path == null) {
                if (searches >= SEARCHES_PER_TICK) continue; // wait for a free search slot
                searches++;
                if (!plan(npc, walk)) {
                    placeAtTarget(npc, walk);
                    it.remove();
                }
                continue;
            }

            if (advance(npc, walk)) {
                it.remove();
            }
        }
    }

    // ─── Planning ─────────────────────────────────────────────────────────────

    /**
     * Plans the next stretch of the walk.
     *
     * @return {@code false} if the walk cannot continue on foot
     */
    private boolean plan(Entity npc, Walk walk) {
        World world = npc.getWorld();
        WorldWalkGrid grid = new WorldWalkGrid(world);
        Location at = npc.getLocation();

        PathNode start = grid.nearestStandable(at.getBlockX(), (int) Math.floor(at.getY() + 0.01), at.getBlockZ(), 1, 3);
        if (walk.goal == null) {
            walk.goal = grid.nearestStandable(walk.target.getBlockX(),
                (int) Math.floor(walk.target.getY() + 0.01), walk.target.getBlockZ(), 2, 3);
        }
        if (start == null || walk.goal == null) {
            return false; // standing in (or heading for) solid rock, the void or an unloaded chunk
        }

        PathResult result = Pathfinder.find(grid, start, walk.goal, SEARCH_BUDGET);
        if (result.reachedGoal()) {
            walk.path = result.nodes();
            walk.pathIndex = 0;
            walk.pathReachesGoal = true;
            return true;
        }

        // Partial path: only worth following if it gets meaningfully closer than last time.
        double remaining = result.nodes().isEmpty()
            ? start.distanceTo(walk.goal)
            : result.nodes().get(result.nodes().size() - 1).distanceTo(walk.goal);
        if (result.isStuck() || remaining > walk.bestRemaining - 1.0) {
            if (++walk.failedPlans >= MAX_FAILED_PLANS) {
                return false;
            }
        }
        if (result.isStuck()) {
            return true; // try again next tick; blocks or chunks may have changed
        }
        walk.bestRemaining = Math.min(walk.bestRemaining, remaining);
        walk.path = result.nodes();
        walk.pathIndex = 0;
        walk.pathReachesGoal = false;
        return true;
    }

    // ─── Walking ──────────────────────────────────────────────────────────────

    /**
     * Moves a councillor along its current path.
     *
     * @return {@code true} if the walk is complete
     */
    private boolean advance(Entity npc, Walk walk) {
        World world = npc.getWorld();
        WorldWalkGrid grid = new WorldWalkGrid(world);
        Location at = npc.getLocation();
        double x = at.getX();
        double z = at.getZ();
        double y = at.getY();
        float yaw = at.getYaw();
        double budget = walk.speed;

        while (budget > 1.0e-6 && walk.pathIndex < walk.path.size()) {
            PathNode node = walk.path.get(walk.pathIndex);
            if (!grid.canStandAt(node.x(), node.y(), node.z())) {
                walk.path = null; // the route changed under our feet (door shut, block placed)
                return false;
            }
            double wx = node.x() + 0.5;
            double wz = node.z() + 0.5;
            double distance = MovementMath.horizontalDistance(x, z, wx, wz);
            if (distance > 1.0e-6) {
                yaw = MovementMath.yawTowards(x, z, wx, wz);
            }
            double[] next = MovementMath.stepTowards(x, z, wx, wz, budget);
            budget -= MovementMath.horizontalDistance(x, z, next[0], next[1]);
            x = next[0];
            z = next[1];

            // Change height at the block boundary, i.e. once inside the waypoint's own cell.
            if (Math.abs(x - wx) <= 0.5 && Math.abs(z - wz) <= 0.5) {
                y = grid.feetY(node.x(), node.y(), node.z());
            }
            if (x == wx && z == wz) {
                walk.pathIndex++;
            } else {
                break;
            }
        }

        npc.teleport(new Location(world, x, y, z, yaw, 0));

        if (walk.pathIndex < walk.path.size()) {
            return false;
        }
        if (!walk.pathReachesGoal) {
            walk.path = null; // end of a partial path: plan the next stretch
            return false;
        }

        // Arrived at the goal cell: finish on the exact spot that was asked for when it lies
        // inside that cell, otherwise stay on the cell centre the path led to.
        PathNode goal = walk.goal;
        Location target = walk.target;
        boolean sameCell = target.getBlockX() == goal.x() && target.getBlockZ() == goal.z();
        double fx = sameCell ? target.getX() : goal.x() + 0.5;
        double fz = sameCell ? target.getZ() : goal.z() + 0.5;
        npc.teleport(new Location(world, fx, grid.feetY(goal.x(), goal.y(), goal.z()), fz, yaw, 0));
        return true;
    }

    /** Puts a councillor at its destination without walking, if that chunk is loaded. */
    private void placeAtTarget(Entity npc, Walk walk) {
        Location target = walk.target;
        World world = target.getWorld();
        if (world == null || !world.isChunkLoaded(target.getBlockX() >> 4, target.getBlockZ() >> 4)) {
            return; // never load a chunk for this; the councillor simply stays put
        }
        WorldWalkGrid grid = new WorldWalkGrid(world);
        PathNode goal = walk.goal != null ? walk.goal : grid.nearestStandable(
            target.getBlockX(), (int) Math.floor(target.getY() + 0.01), target.getBlockZ(), 2, 3);
        Location destination = (goal == null)
            ? target.clone()
            : new Location(world, goal.x() + 0.5, grid.feetY(goal.x(), goal.y(), goal.z()), goal.z() + 0.5);
        destination.setYaw(npc.getLocation().getYaw());
        destination.setPitch(0);
        npc.teleport(destination);
        log.fine("[NpcMover] No walkable route for " + npc.getName() + " — placed at destination.");
    }

    /** One councillor's journey. */
    private static final class Walk {
        final Location target;
        final double speed;
        final long timeoutTicks;
        long ticks;
        PathNode goal;
        List<PathNode> path;
        int pathIndex;
        boolean pathReachesGoal;
        int failedPlans;
        double bestRemaining = Double.MAX_VALUE;

        Walk(Location target, double speed, long timeoutTicks) {
            this.target = target;
            this.speed = speed;
            this.timeoutTicks = timeoutTicks;
        }
    }
}
