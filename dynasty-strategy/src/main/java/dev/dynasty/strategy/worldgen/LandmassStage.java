package dev.dynasty.strategy.worldgen;

import java.util.Arrays;
import java.util.SplittableRandom;

/** Stage 1: coastline, mountain ranges and elevation. */
final class LandmassStage {
    /** Share of the map that is land; a quantile, so every seed gets a comparable continent. */
    private static final double LAND_SHARE = 0.44;

    private LandmassStage() {
    }

    static void run(Draft d) {
        SplittableRandom rng = d.streams.stream("worldgen/landmass");
        MapGrid g = d.grid;
        int n = g.cells();
        Noise warpX = new Noise(rng);
        Noise warpZ = new Noise(rng);
        Noise shape = new Noise(rng);
        double[] raw = new double[g.count()];
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                double u = 2.0 * (x + 0.5) / n - 1;
                double v = 2.0 * (z + 0.5) / n - 1;
                double wu = u + 0.30 * warpX.fbm(u * 1.9, v * 1.9, 5);
                double wv = v + 0.30 * warpZ.fbm(u * 1.9, v * 1.9, 5);
                double r = Math.sqrt(wu * wu + wv * wv + 0.45 * wu * wu * wv * wv);
                double edge = Math.max(Math.abs(u), Math.abs(v));
                double bent = Math.max(Math.abs(wu), Math.abs(wv));
                raw[g.index(x, z)] = 1.15 * shape.fbm(u * 1.9, v * 1.9, 7) - 1.05 * r * r
                        - 1.3 * Noise.smooth(0.62, 1.05, bent) - 6 * Noise.smooth(0.88, 0.97, edge);
            }
        }
        double[] sorted = raw.clone();
        Arrays.sort(sorted);
        double sea = sorted[(int) (sorted.length * (1 - LAND_SHARE))];
        boolean[] land = new boolean[raw.length];
        for (int i = 0; i < raw.length; i++) {
            land[i] = raw[i] > sea;
        }
        fillInlandSeas(g, land);
        keepLargest(g, land, d.mainland);
        distance(g, land, d.coast);
        elevate(d, rng);
    }

    /** Water that cannot reach the map edge becomes land; lakes are hydrology's job. */
    private static void fillInlandSeas(MapGrid g, boolean[] land) {
        boolean[] sea = new boolean[land.length];
        flood(g, 0, i -> !land[i], sea);
        for (int i = 0; i < land.length; i++) {
            land[i] = !sea[i];
        }
    }

    private static void keepLargest(MapGrid g, boolean[] land, boolean[] mainland) {
        boolean[] seen = new boolean[land.length];
        int best = -1;
        int bestSize = 0;
        for (int i = 0; i < land.length; i++) {
            if (land[i] && !seen[i]) {
                int size = flood(g, i, j -> land[j], seen);
                if (size > bestSize) {
                    bestSize = size;
                    best = i;
                }
            }
        }
        flood(g, best, j -> land[j], mainland);
    }

    private static int flood(MapGrid g, int start, java.util.function.IntPredicate open, boolean[] seen) {
        int[] stack = new int[g.count()];
        int top = 0;
        int size = 0;
        stack[top++] = start;
        seen[start] = true;
        while (top > 0) {
            int i = stack[--top];
            size++;
            for (int k = 0; k < 8; k += 2) {
                int j = g.neighbour(i, k);
                if (j >= 0 && !seen[j] && open.test(j)) {
                    seen[j] = true;
                    stack[top++] = j;
                }
            }
        }
        return size;
    }

    /** Two-pass chamfer distance to the shoreline. */
    private static void distance(MapGrid g, boolean[] land, double[] out) {
        int n = g.cells();
        double[] dist = new double[land.length];
        for (int i = 0; i < land.length; i++) {
            dist[i] = 1e9;
            for (int k = 0; k < 8; k += 2) {
                int j = g.neighbour(i, k);
                if (j >= 0 && land[j] != land[i]) {
                    dist[i] = 0.5;
                }
            }
        }
        for (int i = 0; i < dist.length; i++) {
            for (int k = 4; k < 8; k++) {
                int j = g.neighbour(i, k);
                if (j >= 0) {
                    dist[i] = Math.min(dist[i], dist[j] + MapGrid.step(k));
                }
            }
        }
        for (int i = n * n - 1; i >= 0; i--) {
            for (int k = 0; k < 4; k++) {
                int j = g.neighbour(i, k);
                if (j >= 0) {
                    dist[i] = Math.min(dist[i], dist[j] + MapGrid.step(k));
                }
            }
        }
        for (int i = 0; i < dist.length; i++) {
            out[i] = land[i] ? dist[i] : -dist[i];
        }
    }

    private static void elevate(Draft d, SplittableRandom rng) {
        MapGrid g = d.grid;
        double[] ranges = ranges(d, rng);
        Noise hills = new Noise(rng);
        Noise detail = new Noise(rng);
        Noise ridge = new Noise(rng);
        Noise plateau = new Noise(rng);
        int n = g.cells();
        for (int i = 0; i < g.count(); i++) {
            double x = i % n * MapGrid.CELL;
            double z = (double) (i / n) * MapGrid.CELL;
            double c = d.coast[i] * MapGrid.CELL;
            if (c <= 0) {
                d.height[i] = Draft.SEA - 2 - 34 * Noise.smooth(0, 700, -c) - 4 * (1 + detail.fbm(x / 260, z / 260, 3));
                continue;
            }
            double inland = Noise.smooth(0, 1100, c);
            double shore = Noise.smooth(0, 220, c);
            double h = 2.2 + 16 * inland;
            h += shore * 11 * (1 + hills.fbm(x / 720, z / 720, 4));
            h += inland * 26 * Noise.smooth(0.12, 0.45, plateau.fbm(x / 1500, z / 1500, 3));
            h += shore * 2.5 * detail.fbm(x / 150, z / 150, 3);
            double m = ranges[i] * shore;
            h += m * (34 + 118 * ridge.ridged(x / 620, z / 620, 5));
            d.height[i] = Draft.SEA + Math.max(1.2, h);
        }
    }

    /** Mountain influence 0..1 around a few wandering range spines. */
    private static double[] ranges(Draft d, SplittableRandom rng) {
        MapGrid g = d.grid;
        int n = g.cells();
        double[] out = new double[g.count()];
        int count = Math.max(2, Math.round(d.settings.size() / 2700f));
        for (int r = 0; r < count; r++) {
            double x = 0;
            double z = 0;
            for (int attempt = 0; attempt < 200; attempt++) {
                x = rng.nextDouble() * n;
                z = rng.nextDouble() * n;
                int i = g.index((int) x, (int) z);
                if (d.mainland[i] && d.coast[i] > 18 && out[i] < 0.02) {
                    break;
                }
            }
            double angle = rng.nextDouble() * 2 * Math.PI;
            int steps = (int) (n * (0.05 + 0.07 * rng.nextDouble()));
            double width = 13 + 11 * rng.nextDouble();
            for (int s = 0; s < steps; s++) {
                angle += (rng.nextDouble() - 0.5) * 0.55;
                double nx = x + 4 * StrictMath.cos(angle);
                double nz = z + 4 * StrictMath.sin(angle);
                double taper = Math.min(1, Math.min(s + 2, steps - s + 1) / 5.0);
                stamp(g, out, (x + nx) / 2, (z + nz) / 2, width * (0.6 + 0.4 * taper), taper);
                x = nx;
                z = nz;
            }
        }
        // Bend the smooth stamps so foothills and spurs reach out irregularly.
        Noise bendX = new Noise(rng);
        Noise bendZ = new Noise(rng);
        double[] bent = new double[out.length];
        for (int i = 0; i < out.length; i++) {
            double x = i % n;
            double z = (double) (i / n);
            int sx = (int) Math.clamp(x + 17 * bendX.fbm(x / 34, z / 34, 4), 0.0, n - 1.0);
            int sz = (int) Math.clamp(z + 17 * bendZ.fbm(x / 34, z / 34, 4), 0.0, n - 1.0);
            bent[i] = out[g.index(sx, sz)];
        }
        return blur(g, bent);
    }

    private static double[] blur(MapGrid g, double[] in) {
        double[] out = new double[in.length];
        for (int i = 0; i < in.length; i++) {
            double sum = in[i] * 2;
            double w = 2;
            for (int k = 0; k < 8; k++) {
                int j = g.neighbour(i, k);
                if (j >= 0) {
                    sum += in[j];
                    w++;
                }
            }
            out[i] = sum / w;
        }
        return out;
    }

    private static void stamp(MapGrid g, double[] out, double x, double z, double width, double strength) {
        int r = (int) (width * 2);
        for (int cz = (int) z - r; cz <= z + r; cz++) {
            for (int cx = (int) x - r; cx <= x + r; cx++) {
                if (g.contains(cx, cz)) {
                    double dx = cx - x;
                    double dz = cz - z;
                    double q = 1 - Noise.smooth(0, width * 1.7, Math.sqrt(dx * dx + dz * dz));
                    int i = g.index(cx, cz);
                    out[i] = Math.max(out[i], q * strength);
                }
            }
        }
    }
}
