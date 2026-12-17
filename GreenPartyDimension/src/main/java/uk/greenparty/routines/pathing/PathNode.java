package uk.greenparty.routines.pathing;

/**
 * A block cell on a walking path; {@code y} is the cell the walker's feet occupy.
 *
 * @param x block X
 * @param y block Y of the feet cell
 * @param z block Z
 */
public record PathNode(int x, int y, int z) {

    /**
     * Returns the straight-line distance to another node.
     *
     * @param other the other node
     * @return the Euclidean distance between the two cells
     */
    public double distanceTo(PathNode other) {
        double dx = other.x - x;
        double dy = other.y - y;
        double dz = other.z - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
