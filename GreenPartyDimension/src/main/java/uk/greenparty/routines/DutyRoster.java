package uk.greenparty.routines;

import java.util.List;

/**
 * The councillors' daily timetable: which of the four buildings each of them works at during
 * each part of the day.
 *
 * <p>The roster only answers "where should this councillor be now?". It does not move anyone:
 * the routine engine's director turns the answer into a low-priority <em>duty</em> routine
 * for every councillor who is not performing something else (see
 * {@link RoutineManager}), so there is one scheduler and one record of who is busy.</p>
 *
 * <p>The class is free of Bukkit types so it can be unit tested.</p>
 */
public final class DutyRoster {

    /** The four places of work. Each is a named routine location inside a structure. */
    public enum Zone {
        /** The council chamber. */
        COUNCIL_CHAMBER("Council Chamber", "council_chamber",
            "The Council is convening in the Chamber. Governance is happening."),
        /** The compost processing plant. */
        COMPOST_PROCESSING("Compost Processing", "compost_processing",
            "The Council has relocated to Compost Processing. Mid-session soil management."),
        /** The tree farm. */
        TREE_FARM("Tree Farm", "tree_farm",
            "The Council is at the Tree Farm. Reforestation policy review in progress."),
        /** The recycling centre. */
        RECYCLING_CENTRE("Recycling Centre", "recycling_centre",
            "The Council is at the Recycling Centre. Evening waste processing commenced.");

        private final String displayName;
        private final String locationKey;
        private final String arrivalMessage;

        Zone(String displayName, String locationKey, String arrivalMessage) {
            this.displayName = displayName;
            this.locationKey = locationKey;
            this.arrivalMessage = arrivalMessage;
        }

        /**
         * Returns the name shown to players.
         *
         * @return the display name, for example {@code "Tree Farm"}
         */
        public String displayName() {
            return displayName;
        }

        /**
         * Returns the routine location councillors walk to (see {@link KnownLocations}).
         *
         * @return the location key
         */
        public String locationKey() {
            return locationKey;
        }

        /**
         * Returns the line announced when councillors arrive for this duty.
         *
         * @return the announcement without colour codes
         */
        public String arrivalMessage() {
            return arrivalMessage;
        }
    }

    /** Number of duty slots in one 24000-tick day. */
    public static final int SLOTS_PER_DAY = 12;

    /** Length of one duty slot in ticks. */
    public static final long TICKS_PER_SLOT = 2000L;

    private static final List<String> SLOT_NAMES = List.of(
        "Dawn", "Early Morning", "Morning", "Late Morning", "Noon", "Afternoon",
        "Late Afternoon", "Evening", "Dusk", "Night", "Late Night", "Midnight");

    private static final Zone C = Zone.COUNCIL_CHAMBER;
    private static final Zone P = Zone.COMPOST_PROCESSING;
    private static final Zone T = Zone.TREE_FARM;
    private static final Zone R = Zone.RECYCLING_CENTRE;

    /** The two rotas. Half the council follows each, so the buildings are never all empty. */
    private static final Zone[][] ROTAS = {
        {C, C, C, P, P, P, T, T, T, R, R, R},
        {P, P, T, T, R, R, C, C, P, T, R, C},
    };

    private DutyRoster() {
    }

    /**
     * Maps an absolute world game time to one of the {@value #SLOTS_PER_DAY} duty slots.
     *
     * <p>The roster follows the world's absolute game time rather than its time of day: the
     * Verdant Utopia freezes its daylight cycle at noon, so the time of day never changes and
     * the councillors would otherwise stay in one slot forever.</p>
     *
     * @param gameTime absolute game time in ticks (any value, including negative)
     * @return the slot index, {@code 0} to {@code SLOTS_PER_DAY - 1}
     */
    public static int hourSlot(long gameTime) {
        return (int) Math.floorMod(Math.floorDiv(gameTime, TICKS_PER_SLOT), (long) SLOTS_PER_DAY);
    }

    /**
     * Returns the number of the slot a game time falls in, counted from time zero without
     * wrapping at the end of a day. Two game times are in the same duty period exactly when
     * this value is equal.
     *
     * @param gameTime absolute game time in ticks
     * @return the absolute slot number
     */
    public static long absoluteSlot(long gameTime) {
        return Math.floorDiv(gameTime, TICKS_PER_SLOT);
    }

    /**
     * Returns which of the two rotas a councillor follows. The choice depends only on the
     * name, so it is the same after every restart.
     *
     * @param npcName the councillor's name without colour codes
     * @return {@code 0} or {@code 1}
     */
    public static int rotaOf(String npcName) {
        return Math.floorMod(npcName.hashCode(), ROTAS.length);
    }

    /**
     * Returns a councillor's whole day.
     *
     * @param npcName the councillor's name without colour codes
     * @return the zone for each of the {@value #SLOTS_PER_DAY} slots, in order
     */
    public static List<Zone> rota(String npcName) {
        return List.of(ROTAS[rotaOf(npcName)]);
    }

    /**
     * Returns where a councillor should be at a given time.
     *
     * @param npcName  the councillor's name without colour codes
     * @param gameTime absolute game time in ticks
     * @return the zone they are rostered to
     */
    public static Zone zoneAt(String npcName, long gameTime) {
        return ROTAS[rotaOf(npcName)][hourSlot(gameTime)];
    }

    /**
     * Returns the name of a slot, for display.
     *
     * @param slot the slot index, {@code 0} to {@code SLOTS_PER_DAY - 1}
     * @return a name such as {@code "Late Morning"}
     */
    public static String slotName(int slot) {
        return SLOT_NAMES.get(Math.floorMod(slot, SLOTS_PER_DAY));
    }

    /**
     * Returns a stable offset of up to two blocks in each direction for a councillor, so that
     * colleagues rostered to the same zone do not all stand on one block.
     *
     * @param npcName the councillor's name without colour codes
     * @return a two element array {@code {dx, dz}}, each between -2 and 2
     */
    public static int[] spreadOffset(String npcName) {
        int hash = Math.floorMod(npcName.hashCode(), 25);
        return new int[]{hash % 5 - 2, hash / 5 - 2};
    }
}
