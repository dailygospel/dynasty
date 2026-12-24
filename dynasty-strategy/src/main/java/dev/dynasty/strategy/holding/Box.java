package dev.dynasty.strategy.holding;

/**
 * A box of blocks, both corners included.
 *
 * @param x0 lowest x
 * @param y0 lowest y
 * @param z0 lowest z
 * @param x1 highest x
 * @param y1 highest y
 * @param z1 highest z
 */
public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
    /** Checks the corners. */
    public Box {
        if (x1 < x0 || y1 < y0 || z1 < z0) {
            throw new IllegalArgumentException("Corners in the wrong order");
        }
    }

    /**
     * @param ax one corner
     * @param ay one corner
     * @param az one corner
     * @param bx the opposite corner
     * @param by the opposite corner
     * @param bz the opposite corner
     * @return the box between them
     */
    public static Box between(int ax, int ay, int az, int bx, int by, int bz) {
        return new Box(Math.min(ax, bx), Math.min(ay, by), Math.min(az, bz), Math.max(ax, bx), Math.max(ay, by), Math.max(az, bz));
    }

    /** @return blocks from west to east */
    public int width() {
        return x1 - x0 + 1;
    }

    /** @return blocks from bottom to top */
    public int height() {
        return y1 - y0 + 1;
    }

    /** @return blocks from north to south */
    public int depth() {
        return z1 - z0 + 1;
    }

    /**
     * @param x block
     * @param y block
     * @param z block
     * @return whether it lies inside
     */
    public boolean has(int x, int y, int z) {
        return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
    }

    /**
     * @param o another box
     * @return whether they share a block
     */
    public boolean meets(Box o) {
        return x0 <= o.x1 && o.x0 <= x1 && y0 <= o.y1 && o.y0 <= y1 && z0 <= o.z1 && o.z0 <= z1;
    }
}
