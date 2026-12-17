package uk.greenparty.routines;

import java.util.Locale;
import java.util.Set;

/**
 * The names of the conditions understood by CONDITIONAL steps and by a routine's own
 * {@code conditions:} list. Evaluation lives in {@link RoutineManager#checkCondition}; the
 * names are kept here so the loader and the tests can validate {@code routines.yml}.
 */
public final class RoutineConditions {

    /** Every known condition name, in lower case. */
    public static final Set<String> KNOWN = Set.of(
        "players_online",
        "players_nearby",
        "eco_score_high",
        "eco_score_low",
        "time_day",
        "time_night",
        "debate_not_active"
    );

    private RoutineConditions() {
    }

    /**
     * Returns whether a condition name is understood.
     *
     * @param condition the name from {@code routines.yml}; may be {@code null}
     * @return {@code true} if the engine can evaluate it
     */
    public static boolean isKnown(String condition) {
        return condition != null && KNOWN.contains(condition.trim().toLowerCase(Locale.ROOT));
    }
}
