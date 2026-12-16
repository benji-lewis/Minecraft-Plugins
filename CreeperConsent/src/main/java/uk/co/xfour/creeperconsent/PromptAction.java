package uk.co.xfour.creeperconsent;

/**
 * The choices a player can make in the consent prompt.
 */
public enum PromptAction {
    /** Let the creeper explode. */
    ACCEPT(3),
    /** Send the creeper away. */
    DENY(5),
    /** A click that does not land on a button. */
    NONE(-1);

    /** Number of slots in the prompt inventory. */
    public static final int PROMPT_SIZE = 9;

    private final int slot;

    PromptAction(int slot) {
        this.slot = slot;
    }

    /**
     * Returns the prompt slot holding this action's button.
     *
     * @return the slot index, or {@code -1} for {@link #NONE}
     */
    public int slot() {
        return slot;
    }

    /**
     * Resolves the action for a clicked raw slot.
     *
     * @param rawSlot the raw slot reported by the click event
     * @return the matching action, or {@link #NONE} when the slot is not a button
     */
    public static PromptAction fromSlot(int rawSlot) {
        if (rawSlot == ACCEPT.slot) {
            return ACCEPT;
        }
        if (rawSlot == DENY.slot) {
            return DENY;
        }
        return NONE;
    }
}
