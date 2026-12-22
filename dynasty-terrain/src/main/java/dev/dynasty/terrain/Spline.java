package dev.dynasty.terrain;

import dev.dynasty.strategy.worldgen.MapGrid;

/**
 * Uniform cubic B-spline over a cell grid. Smooth in slope as well as value, so the 16-block cells never show as facets.
 */
final class Spline {
    private final int n;
    private final float[] v;

    Spline(int n, float[] v) {
        this.n = n;
        this.v = v;
    }

    /**
     * @param x world x
     * @param z world z
     * @return smoothed value; the edge cells extend outwards forever
     */
    double at(double x, double z) {
        double fx = (x + 0.5 - MapGrid.CELL / 2.0) / MapGrid.CELL + n / 2;
        double fz = (z + 0.5 - MapGrid.CELL / 2.0) / MapGrid.CELL + n / 2;
        int ix = (int) Math.floor(fx);
        int iz = (int) Math.floor(fz);
        double tx = fx - ix;
        double tz = fz - iz;
        double x0 = (1 - tx) * (1 - tx) * (1 - tx) / 6;
        double x1 = (3 * tx * tx * tx - 6 * tx * tx + 4) / 6;
        double x3 = tx * tx * tx / 6;
        double x2 = 1 - x0 - x1 - x3;
        double z0 = (1 - tz) * (1 - tz) * (1 - tz) / 6;
        double z1 = (3 * tz * tz * tz - 6 * tz * tz + 4) / 6;
        double z3 = tz * tz * tz / 6;
        double z2 = 1 - z0 - z1 - z3;
        int a = clamp(ix - 1);
        int b = clamp(ix);
        int c = clamp(ix + 1);
        int d = clamp(ix + 2);
        return z0 * row(clamp(iz - 1), a, b, c, d, x0, x1, x2, x3) + z1 * row(clamp(iz), a, b, c, d, x0, x1, x2, x3)
                + z2 * row(clamp(iz + 1), a, b, c, d, x0, x1, x2, x3) + z3 * row(clamp(iz + 2), a, b, c, d, x0, x1, x2, x3);
    }

    private double row(int z, int a, int b, int c, int d, double x0, double x1, double x2, double x3) {
        int o = z * n;
        return v[o + a] * x0 + v[o + b] * x1 + v[o + c] * x2 + v[o + d] * x3;
    }

    private int clamp(int i) {
        return Math.clamp(i, 0, n - 1);
    }
}
