package uk.greenparty.routines.steps;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import uk.greenparty.routines.DutyRoster;
import uk.greenparty.routines.MovementMath;
import uk.greenparty.routines.NpcRoutineState;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.RoutineStep;

/**
 * DutyStep — a councillor's ordinary working day, as one step of a one-person routine.
 *
 * <p>The councillor strolls to the building the {@link DutyRoster} assigns them, stays there
 * and greets (or heckles) players who come close. The step is finished when the roster sends
 * them somewhere else; the director then starts a new duty routine for the new building.</p>
 *
 * <p>Because duty is an ordinary routine (flagged {@code ambient}), the routine engine is the
 * only thing that ever decides what a councillor is doing: a performance simply pre-empts the
 * duty routine, and when it ends the councillor is idle and is put back on duty.</p>
 */
public class DutyStep implements RoutineStep {

    /** How often a councillor on duty is looked at. */
    private static final int CHECK_TICKS = 20;

    /** How close (horizontally) a councillor must be to count as having arrived. */
    private static final double ARRIVAL_RADIUS = 3.0;

    /** Minimum ticks between two attempts to send the councillor walking. */
    private static final long REWALK_INTERVAL_TICKS = 200L;

    private static final String SCRATCH_TARGET = "duty_target";
    private static final String SCRATCH_LAST_WALK = "duty_last_walk";
    private static final String SCRATCH_ANNOUNCED = "duty_announced";
    private static final String SCRATCH_DONE = "duty_done";

    private final DutyRoster.Zone zone;
    private final double blocksPerTick;

    /**
     * Creates the step.
     *
     * @param zone          the building the councillor works at
     * @param blocksPerTick the strolling speed
     */
    public DutyStep(DutyRoster.Zone zone, double blocksPerTick) {
        this.zone = zone;
        this.blocksPerTick = blocksPerTick;
    }

    /**
     * Returns the building this duty is at.
     *
     * @return the zone
     */
    public DutyRoster.Zone getZone() {
        return zone;
    }

    @Override
    public StepType getType() {
        return StepType.DUTY;
    }

    @Override
    public int execute(Entity npc, NpcRoutineState state, RoutineManager manager) {
        World world = npc.getWorld();
        String name = manager.getNpcDisplayName(npc);

        if (DutyRoster.zoneAt(name, world.getGameTime()) != zone) {
            state.setScratch(SCRATCH_DONE, true); // the shift is over
            return 0;
        }
        if (world.getPlayers().isEmpty()) {
            return CHECK_TICKS * 5; // nobody to work for: stay put
        }

        Location target = (Location) state.getScratch(SCRATCH_TARGET);
        if (target == null) {
            Location base = manager.resolveLocation(zone.locationKey(), world);
            if (base == null) return CHECK_TICKS;
            int[] spread = DutyRoster.spreadOffset(name);
            target = RoutineManager.snapToStandable(base.clone().add(spread[0], 0, spread[1]));
            state.setScratch(SCRATCH_TARGET, target);
        }

        if (manager.getMover().isMoving(npc.getUniqueId())) {
            return CHECK_TICKS; // on the way
        }

        Location here = npc.getLocation();
        double distance = MovementMath.horizontalDistance(here.getX(), here.getZ(), target.getX(), target.getZ());
        if (distance <= ARRIVAL_RADIUS) {
            if (!state.getScratchBool(SCRATCH_ANNOUNCED, false)) {
                state.setScratch(SCRATCH_ANNOUNCED, true);
                manager.announceDutyArrival(world, zone);
            }
            manager.greetNearbyPlayers(npc);
            return CHECK_TICKS;
        }

        // Not there and not walking: set off, but not more than once every few seconds (the
        // last walk may have ended early because the way is blocked).
        long now = manager.currentTick();
        Object lastWalk = state.getScratch(SCRATCH_LAST_WALK);
        if (!(lastWalk instanceof Long last) || now - last >= REWALK_INTERVAL_TICKS) {
            state.setScratch(SCRATCH_LAST_WALK, now);
            manager.getMover().walkTo(npc, target, blocksPerTick);
        }
        return CHECK_TICKS;
    }

    @Override
    public boolean isComplete(NpcRoutineState state) {
        return state.getScratchBool(SCRATCH_DONE, false);
    }

    @Override
    public String describe() {
        return "Duty[" + zone.displayName() + "]";
    }
}
