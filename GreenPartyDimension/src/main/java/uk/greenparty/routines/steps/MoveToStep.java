package uk.greenparty.routines.steps;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import uk.greenparty.routines.NpcRoutineState;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.RoutineStep;

/**
 * MoveToStep — Walk or teleport an NPC to a named location or world coordinates.
 *
 * <p>{@code Speed.WALK}: the councillor walks there along a path found by the routine
 * engine's pathfinder (around walls, through doorways, up and down single steps).
 * {@code Speed.TELEPORT}: instant.</p>
 *
 * <p>The step itself never pauses, so several MOVE_TO steps in a row set everyone walking at
 * the same time. By default the routine then holds at the next step of any other type until
 * the walkers have arrived; set {@code wait: false} for a councillor who should keep walking
 * while the script carries on.</p>
 *
 * <pre>
 *   - type: MOVE_TO
 *     npc: "Councillor Wheatgrass"   # optional — defaults to the routine's driver
 *     location: "council_chamber"    # named location OR "x,y,z" coordinate string
 *     speed: WALK                    # WALK | TELEPORT
 *     wait: true                     # hold the script until they arrive (default true)
 * </pre>
 */
public class MoveToStep implements RoutineStep {

    public enum Speed { WALK, TELEPORT }

    private final String targetNpcName; // null = "self" (the NPC executing this step)
    private final String locationKey;   // named location or "x,y,z"
    private final Speed speed;
    private final boolean wait;

    /**
     * Creates a step the routine waits for.
     *
     * @param targetNpcName the councillor to move, or {@code null} for the routine's driver
     * @param locationKey   a named location or an {@code "x,y,z"} string
     * @param speed         walk or teleport
     */
    public MoveToStep(String targetNpcName, String locationKey, Speed speed) {
        this(targetNpcName, locationKey, speed, true);
    }

    /**
     * Creates a step.
     *
     * @param targetNpcName the councillor to move, or {@code null} for the routine's driver
     * @param locationKey   a named location or an {@code "x,y,z"} string
     * @param speed         walk or teleport
     * @param wait          whether the routine holds at the next non-movement step until
     *                      this councillor has arrived
     */
    public MoveToStep(String targetNpcName, String locationKey, Speed speed, boolean wait) {
        this.targetNpcName = targetNpcName;
        this.locationKey = locationKey;
        this.speed = speed;
        this.wait = wait;
    }

    @Override
    public StepType getType() { return StepType.MOVE_TO; }

    /**
     * Returns the location this step moves to.
     *
     * @return the location key from {@code routines.yml}
     */
    public String getLocationKey() { return locationKey; }

    @Override
    public int execute(Entity npc, NpcRoutineState state, RoutineManager manager) {
        // If a different NPC is named, resolve it; otherwise use self
        Entity target = (targetNpcName != null)
            ? manager.findNpc(targetNpcName)
            : npc;

        if (target == null) return 0; // NPC not found — skip gracefully

        Location dest = manager.resolveLocation(locationKey, target.getWorld());
        if (dest == null) return 0; // Unknown location — skip
        if (target.getWorld() != dest.getWorld()) return 0; // different world — cannot go there

        if (speed == Speed.TELEPORT) {
            manager.placeNpc(target, dest);
        } else {
            manager.walkNpc(target, dest, state.getCurrentRoutine(), wait);
        }
        return 0; // never pauses: the routine engine holds the script until walkers arrive
    }

    @Override
    public String describe() {
        String who = (targetNpcName != null) ? targetNpcName : "self";
        return String.format("MoveTo[%s → %s, speed=%s%s]", who, locationKey, speed, wait ? "" : ", no wait");
    }
}
