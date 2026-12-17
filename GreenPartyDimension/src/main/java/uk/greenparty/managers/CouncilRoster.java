package uk.greenparty.managers;

import java.util.List;

/**
 * The names of the Green Council members, without colour codes, in spawn order.
 *
 * <p>This list is deliberately free of any Bukkit types so that it can be loaded in plain unit
 * tests (for example to check that every NPC referenced by {@code routines.yml} really exists).
 * {@link NpcManager} verifies at start-up that it matches the councillor definitions it spawns;
 * when a councillor is added, renamed or removed there, update this list too.</p>
 */
public final class CouncilRoster {

    /** Colour-stripped councillor names in spawn order. */
    public static final List<String> NAMES = List.of(
        "Councillor Wheatgrass",
        "Recycling Evangelist Bramble",
        "Elder Composting Sage Fern",
        "Protest Coordinator Meadow",
        "Sub-Councillor Heather",
        "Fundraising Captain Sorrel",
        "Policy Officer Sedge",
        "Junior Researcher Willow",
        "Environmental Auditor Clover",
        "Chief Eco-Warrior Briar",
        "Treasurer Daisy",
        "Sustainability Guru Moss",
        "Newly Elected Member Reed"
    );

    private CouncilRoster() {
    }

    /**
     * Returns whether a councillor with this exact (colour-stripped) name exists.
     *
     * @param name the name to look up; may be {@code null}
     * @return {@code true} if the name belongs to a councillor
     */
    public static boolean contains(String name) {
        return name != null && NAMES.contains(name);
    }
}
