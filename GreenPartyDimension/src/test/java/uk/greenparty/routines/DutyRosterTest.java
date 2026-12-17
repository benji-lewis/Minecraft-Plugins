package uk.greenparty.routines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import uk.greenparty.managers.CouncilRoster;

/**
 * Tests for {@link DutyRoster}, the councillors' daily timetable.
 */
class DutyRosterTest {

    @Test
    void slotAdvancesEveryTwoThousandTicks() {
        assertEquals(0, DutyRoster.hourSlot(0));
        assertEquals(0, DutyRoster.hourSlot(1999));
        assertEquals(1, DutyRoster.hourSlot(2000));
        assertEquals(11, DutyRoster.hourSlot(23999));
    }

    @Test
    void slotWrapsAndKeepsMovingOnLongRunningWorlds() {
        // The dimension freezes its time of day at noon; slots must still change as
        // absolute game time passes, including far beyond a single day.
        assertEquals(0, DutyRoster.hourSlot(24000));
        long late = 10_000_000_000L;
        assertNotEquals(DutyRoster.hourSlot(late), DutyRoster.hourSlot(late + 2000));
        assertEquals(11, DutyRoster.hourSlot(-1), "negative times must not yield a negative slot");
    }

    @Test
    void absoluteSlotTellsDutyPeriodsApart() {
        assertEquals(DutyRoster.absoluteSlot(4000), DutyRoster.absoluteSlot(5999));
        assertNotEquals(DutyRoster.absoluteSlot(5999), DutyRoster.absoluteSlot(6000));
        // The same time of day one day later is a different duty period.
        assertNotEquals(DutyRoster.absoluteSlot(100), DutyRoster.absoluteSlot(24100));
        assertEquals(DutyRoster.hourSlot(100), DutyRoster.hourSlot(24100));
    }

    @Test
    void everyCouncillorHasAFullDayThatVisitsEveryBuilding() {
        for (String name : CouncilRoster.NAMES) {
            List<DutyRoster.Zone> rota = DutyRoster.rota(name);
            assertEquals(DutyRoster.SLOTS_PER_DAY, rota.size(), name);
            assertEquals(EnumSet.allOf(DutyRoster.Zone.class), EnumSet.copyOf(rota), name);
            for (int slot = 0; slot < DutyRoster.SLOTS_PER_DAY; slot++) {
                assertSame(rota.get(slot), DutyRoster.zoneAt(name, slot * DutyRoster.TICKS_PER_SLOT + 7), name);
            }
        }
    }

    @Test
    void theRotaDependsOnlyOnTheNameAndBothRotasAreInUse() {
        Set<Integer> used = new HashSet<>();
        for (String name : CouncilRoster.NAMES) {
            int rota = DutyRoster.rotaOf(name);
            assertTrue(rota == 0 || rota == 1, name);
            assertEquals(rota, DutyRoster.rotaOf(name));
            used.add(rota);
        }
        assertEquals(Set.of(0, 1), used, "the council should be spread over both rotas");
    }

    @Test
    void everyZoneIsALocationRoutinesKnow() {
        for (DutyRoster.Zone zone : DutyRoster.Zone.values()) {
            assertTrue(KnownLocations.isKnown(zone.locationKey()), zone.locationKey());
            assertTrue(!zone.displayName().isBlank() && !zone.arrivalMessage().isBlank());
        }
    }

    @Test
    void spreadKeepsColleaguesWithinTwoBlocksAndIsStable() {
        Set<String> distinct = new HashSet<>();
        for (String name : CouncilRoster.NAMES) {
            int[] spread = DutyRoster.spreadOffset(name);
            assertEquals(2, spread.length);
            assertTrue(Math.abs(spread[0]) <= 2 && Math.abs(spread[1]) <= 2, name);
            assertEquals(spread[0], DutyRoster.spreadOffset(name)[0]);
            distinct.add(spread[0] + "," + spread[1]);
        }
        assertTrue(distinct.size() >= 4, "councillors should not all stand on one block: " + distinct);
    }

    @Test
    void slotNamesCoverTheDay() {
        Set<String> names = new HashSet<>();
        for (int slot = 0; slot < DutyRoster.SLOTS_PER_DAY; slot++) {
            names.add(DutyRoster.slotName(slot));
        }
        assertEquals(DutyRoster.SLOTS_PER_DAY, names.size());
        assertEquals(DutyRoster.slotName(0), DutyRoster.slotName(DutyRoster.SLOTS_PER_DAY));
    }
}
