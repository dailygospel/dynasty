package dev.dynasty.terrain;

/**
 * A block to stand in and a direction to look.
 *
 * @param x block x
 * @param y block y
 * @param z block z
 * @param side which way to look, clockwise from south, as Minecraft counts horizontal directions
 */
public record Spot(int x, int y, int z, int side) {
    /** @return the direction as a yaw in degrees */
    public float yaw() {
        return side * 90;
    }

    /**
     * @param o another spot
     * @return level distance between the two
     */
    public double distance(Spot o) {
        return Math.hypot(x - o.x, z - o.z);
    }
}
