package uk.greenparty.routines.pathing;

/**
 * The view of the world a {@link Pathfinder} needs: which block cells a councillor can stand
 * in and which cells are obstructed.
 *
 * <p>Coordinates are block coordinates; {@code y} is the cell the councillor's feet occupy.
 * The interface is free of Bukkit types so the path search can be unit tested against a
 * hand-built grid.</p>
 */
public interface WalkGrid {

    /**
     * Returns whether a councillor can stand with their feet in the given cell: there is a
     * floor underneath and both the feet cell and the head cell above it are free.
     *
     * @param x block X
     * @param y block Y of the feet cell
     * @param z block Z
     * @return {@code true} if the cell is a valid standing position
     */
    boolean canStandAt(int x, int y, int z);

    /**
     * Returns whether a cell is obstructed for a body passing through it. Used for head room
     * when stepping up, for the column walked off when dropping down and to stop diagonal
     * moves cutting through wall corners.
     *
     * @param x block X
     * @param y block Y
     * @param z block Z
     * @return {@code true} if a body cannot occupy the cell
     */
    boolean isBlocked(int x, int y, int z);
}
