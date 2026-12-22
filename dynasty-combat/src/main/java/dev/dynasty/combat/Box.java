package dev.dynasty.combat;

import org.joml.Vector3dc;

/**
 * An upright box in the world, in blocks.
 *
 * @param minX west
 * @param minY bottom
 * @param minZ north
 * @param maxX east
 * @param maxY top
 * @param maxZ south
 */
public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
    /**
     * @param x middle
     * @param y feet
     * @param z middle
     * @param width width and depth
     * @param height height
     * @return the box of somebody standing there
     */
    public static Box standing(double x, double y, double z, double width, double height) {
        double r = width / 2;
        return new Box(x - r, y, z - r, x + r, y + height, z + r);
    }

    /**
     * Follows a point moving in a straight line.
     *
     * @param from start
     * @param to end
     * @param margin blocks by which the box is widened
     * @return how much of the way it covers before touching the box, 0 to 1; NaN if it never does
     */
    public double entry(Vector3dc from, Vector3dc to, double margin) {
        double near = 0;
        double far = 1;
        double[] a = {from.x(), from.y(), from.z()};
        double[] b = {to.x(), to.y(), to.z()};
        double[] lo = {minX - margin, minY - margin, minZ - margin};
        double[] hi = {maxX + margin, maxY + margin, maxZ + margin};
        for (int i = 0; i < 3; i++) {
            double d = b[i] - a[i];
            if (Math.abs(d) < 1e-12) {
                if (a[i] < lo[i] || a[i] > hi[i]) {
                    return Double.NaN;
                }
                continue;
            }
            double t0 = (lo[i] - a[i]) / d;
            double t1 = (hi[i] - a[i]) / d;
            near = Math.max(near, Math.min(t0, t1));
            far = Math.min(far, Math.max(t0, t1));
        }
        return near <= far ? near : Double.NaN;
    }
}
