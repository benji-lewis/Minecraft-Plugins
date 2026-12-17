package uk.co.xfour.spacetravel;

import java.util.Arrays;

/**
 * Pure helpers for the per-chunk list of launch pad positions.
 *
 * <p>Launch pads are lodestones, which have no block entity to hold data, so their positions are stored as packed
 * integers in the persistent data container of the chunk that contains them.</p>
 */
public final class LaunchPadIndex {
    private LaunchPadIndex() {
    }

    /**
     * Packs a block position into a value that is unique within its chunk.
     *
     * @param x the block X coordinate
     * @param y the block Y coordinate
     * @param z the block Z coordinate
     * @return the packed position
     */
    public static int pack(int x, int y, int z) {
        return ((y & 0xFFFF) << 8) | ((x & 0xF) << 4) | (z & 0xF);
    }

    /**
     * Checks whether a packed position is present.
     *
     * @param positions the stored positions, may be {@code null}
     * @param packed the packed position to look for
     * @return {@code true} if the position is stored
     */
    public static boolean contains(int[] positions, int packed) {
        if (positions == null) {
            return false;
        }
        for (int position : positions) {
            if (position == packed) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the stored positions with one more position added.
     *
     * @param positions the stored positions, may be {@code null}
     * @param packed the packed position to add
     * @return a new array including the position, or the original array if it was already present
     */
    public static int[] add(int[] positions, int packed) {
        if (positions == null) {
            return new int[] {packed};
        }
        if (contains(positions, packed)) {
            return positions;
        }
        int[] result = Arrays.copyOf(positions, positions.length + 1);
        result[positions.length] = packed;
        return result;
    }

    /**
     * Returns the stored positions with one position removed.
     *
     * @param positions the stored positions, may be {@code null}
     * @param packed the packed position to remove
     * @return a new array without the position; empty if nothing is left
     */
    public static int[] remove(int[] positions, int packed) {
        if (positions == null) {
            return new int[0];
        }
        return Arrays.stream(positions).filter(position -> position != packed).toArray();
    }
}
