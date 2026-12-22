package dev.dynasty.terrain;

import java.util.Arrays;

/** Finds which points of a long polyline set lie near a chunk. Built once, then read-only. */
final class SampleIndex {
    private static final int[] NONE = {};
    private final int half;
    private final int width;
    private final int[][] buckets;

    /**
     * @param size continent edge in blocks
     * @param xs sample x
     * @param zs sample z
     * @param reach how far each sample can influence a column, in blocks
     */
    SampleIndex(int size, double[] xs, double[] zs, double[] reach) {
        half = size / 32 + 8;
        width = half * 2;
        buckets = new int[width * width][];
        int[] count = new int[width * width];
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < xs.length; i++) {
                // One extra block: chunks are computed with a one-block border.
                double r = reach[i] + 1;
                int x0 = cell(xs[i] - r);
                int x1 = cell(xs[i] + r);
                int z0 = cell(zs[i] - r);
                int z1 = cell(zs[i] + r);
                for (int z = z0; z <= z1; z++) {
                    for (int x = x0; x <= x1; x++) {
                        int b = z * width + x;
                        if (pass == 1) {
                            if (buckets[b] == null) {
                                buckets[b] = new int[count[b]];
                                count[b] = 0;
                            }
                            buckets[b][count[b]] = i;
                        }
                        count[b]++;
                    }
                }
            }
        }
        for (int[] b : buckets) {
            if (b != null) {
                Arrays.sort(b);
            }
        }
    }

    private int cell(double block) {
        return Math.clamp((int) Math.floor(block / 16) + half, 0, width - 1);
    }

    int[] near(int chunkX, int chunkZ) {
        int x = chunkX + half;
        int z = chunkZ + half;
        if (x < 0 || z < 0 || x >= width || z >= width) {
            return NONE;
        }
        int[] b = buckets[z * width + x];
        return b == null ? NONE : b;
    }
}
