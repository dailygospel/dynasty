package dev.dynasty.strategy.worldgen;

import java.util.SplittableRandom;

/**
 * Seeded 2D gradient noise. Uses only IEEE basic arithmetic, so results are bit-identical on every platform.
 */
public final class Noise {
    private static final double[] GX = new double[16];
    private static final double[] GZ = new double[16];

    static {
        for (int i = 0; i < 16; i++) {
            GX[i] = StrictMath.cos(i * Math.PI / 8);
            GZ[i] = StrictMath.sin(i * Math.PI / 8);
        }
    }

    private final int[] perm = new int[512];
    private final double ox;
    private final double oz;

    /**
     * @param rng seeds the permutation
     */
    public Noise(SplittableRandom rng) {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        for (int i = 255; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            perm[i] = p[i & 255];
        }
        ox = rng.nextDouble() * 256;
        oz = rng.nextDouble() * 256;
    }

    /**
     * One octave.
     *
     * @param x x in noise units
     * @param z z in noise units
     * @return roughly -1..1
     */
    public double at(double x, double z) {
        x += ox;
        z += oz;
        double fx = Math.floor(x);
        double fz = Math.floor(z);
        int ix = (int) fx & 255;
        int iz = (int) fz & 255;
        double dx = x - fx;
        double dz = z - fz;
        double u = dx * dx * dx * (dx * (dx * 6 - 15) + 10);
        double v = dz * dz * dz * (dz * (dz * 6 - 15) + 10);
        double a = lerp(u, grad(ix, iz, dx, dz), grad(ix + 1, iz, dx - 1, dz));
        double b = lerp(u, grad(ix, iz + 1, dx, dz - 1), grad(ix + 1, iz + 1, dx - 1, dz - 1));
        return lerp(v, a, b) * 1.5;
    }

    /**
     * Fractal sum.
     *
     * @param x x in noise units
     * @param z z in noise units
     * @param octaves octaves, each half as strong
     * @return roughly -1..1
     */
    public double fbm(double x, double z, int octaves) {
        double sum = 0;
        double amp = 1;
        double norm = 0;
        for (int i = 0; i < octaves; i++) {
            sum += at(x, z) * amp;
            norm += amp;
            amp *= 0.5;
            x = x * 2.03 + 17.1;
            z = z * 2.03 - 9.7;
        }
        return sum / norm;
    }

    /**
     * Sharp-crested ridges.
     *
     * @param x x in noise units
     * @param z z in noise units
     * @param octaves octaves, each half as strong
     * @return 0..1
     */
    public double ridged(double x, double z, int octaves) {
        double sum = 0;
        double amp = 1;
        double norm = 0;
        for (int i = 0; i < octaves; i++) {
            double n = 1 - Math.min(1, Math.abs(at(x, z)));
            sum += n * n * amp;
            norm += amp;
            amp *= 0.5;
            x = x * 2.07 + 31.7;
            z = z * 2.07 - 12.3;
        }
        return sum / norm;
    }

    private double grad(int ix, int iz, double dx, double dz) {
        int h = perm[perm[ix & 255] + (iz & 255)] & 15;
        return GX[h] * dx + GZ[h] * dz;
    }

    /**
     * @param t weight of {@code b}
     * @param a value at 0
     * @param b value at 1
     * @return the blend
     */
    public static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    /**
     * Smoothstep.
     *
     * @param edge0 where the result is 0
     * @param edge1 where the result is 1
     * @param x position
     * @return 0..1
     */
    public static double smooth(double edge0, double edge1, double x) {
        double t = Math.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3 - 2 * t);
    }
}
