package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Good;
import dev.dynasty.content.GoodCategory;
import dev.dynasty.content.Terrain;
import java.util.Arrays;
import java.util.SplittableRandom;

/** Stage 3: partitions the mainland into regions whose borders prefer ridgelines. */
final class RegionStage {
    static final int MIN_REGIONS = 40;
    static final int MAX_REGIONS = 80;

    private RegionStage() {
    }

    static void run(Draft d) {
        SplittableRandom rng = d.streams.stream("worldgen/regions");
        MapGrid g = d.grid;
        int land = 0;
        for (boolean b : d.mainland) {
            land += b ? 1 : 0;
        }
        double km2 = land * (double) (MapGrid.CELL * MapGrid.CELL) / 1e6;
        int count = (int) Math.clamp(Math.round(km2 / 0.62), (long) MIN_REGIONS, (long) MAX_REGIONS);
        int[] seeds = seeds(d, rng, count);
        for (int pass = 0; pass < 3; pass++) {
            grow(d, seeds);
            if (pass < 2) {
                recentre(d, seeds);
            }
        }
        describe(d, seeds, rng);
    }

    /** Mitchell's best-candidate sampling: evenly spread but irregular. */
    private static int[] seeds(Draft d, SplittableRandom rng, int count) {
        int[] out = new int[count];
        for (int k = 0; k < count; k++) {
            double best = -1;
            for (int c = 0; c < 24; c++) {
                int i;
                do {
                    i = rng.nextInt(d.grid.count());
                } while (!d.mainland[i]);
                double near = 1e9;
                for (int p = 0; p < k; p++) {
                    near = Math.min(near, d.grid.distance(i, out[p]));
                }
                if (near > best) {
                    best = near;
                    out[k] = i;
                }
            }
        }
        return out;
    }

    private static void grow(Draft d, int[] seeds) {
        MapGrid g = d.grid;
        double[] cost = new double[g.count()];
        Arrays.fill(cost, Double.MAX_VALUE);
        Arrays.fill(d.region, -1);
        CellQueue q = new CellQueue();
        for (int r = 0; r < seeds.length; r++) {
            cost[seeds[r]] = 0;
            d.region[seeds[r]] = r;
            q.add(0, seeds[r]);
        }
        while (!q.isEmpty()) {
            double c = q.minKey();
            int i = q.poll();
            if (c > cost[i]) {
                continue;
            }
            for (int k = 0; k < 8; k++) {
                int j = g.neighbour(i, k);
                if (j < 0 || !d.mainland[j]) {
                    continue;
                }
                double climb = Math.abs(d.height[j] - d.height[i]);
                double next = c + MapGrid.step(k) * (1 + 0.28 * climb);
                if (next < cost[j]) {
                    cost[j] = next;
                    d.region[j] = d.region[i];
                    q.add(next, j);
                }
            }
        }
    }

    /** Lloyd step: moves each seed to the region cell nearest its centroid. */
    private static void recentre(Draft d, int[] seeds) {
        int n = d.grid.cells();
        long[] sx = new long[seeds.length];
        long[] sz = new long[seeds.length];
        int[] c = new int[seeds.length];
        for (int i = 0; i < d.region.length; i++) {
            int r = d.region[i];
            if (r >= 0) {
                sx[r] += i % n;
                sz[r] += i / n;
                c[r]++;
            }
        }
        double[] best = new double[seeds.length];
        Arrays.fill(best, Double.MAX_VALUE);
        for (int i = 0; i < d.region.length; i++) {
            int r = d.region[i];
            if (r >= 0) {
                double dx = i % n - (double) sx[r] / c[r];
                double dz = i / n - (double) sz[r] / c[r];
                double q = dx * dx + dz * dz;
                if (q < best[r]) {
                    best[r] = q;
                    seeds[r] = i;
                }
            }
        }
    }

    private static void describe(Draft d, int[] seeds, SplittableRandom rng) {
        MapGrid g = d.grid;
        int[][] tally = new int[seeds.length][Terrain.values().length];
        for (int s : seeds) {
            Draft.RegionDraft r = new Draft.RegionDraft();
            r.seedCell = s;
            r.richness = new double[d.content.goods().size()];
            for (Good good : d.content.goods()) {
                double x = rng.nextDouble();
                // Farmland is dependable; ore, timber and the like are what make one region richer than the next.
                r.richness[good.index()] = good.category() == GoodCategory.RAW ? 0.35 + 1.5 * x * x : 0.85 + 0.3 * x;
            }
            d.regions.add(r);
        }
        for (int i = 0; i < d.region.length; i++) {
            if (d.region[i] < 0) {
                continue;
            }
            Draft.RegionDraft r = d.regions.get(d.region[i]);
            r.cells++;
            r.ley += d.ley[i];
            tally[d.region[i]][d.terrain[i].ordinal()]++;
            r.coastal |= d.coast[i] < 1.5;
            for (int k = 0; k < 8; k += 2) {
                int j = g.neighbour(i, k);
                if (j >= 0 && d.region[j] >= 0 && d.region[j] != d.region[i]) {
                    r.neighbours.add(d.region[j]);
                }
            }
        }
        for (int k = 0; k < seeds.length; k++) {
            Draft.RegionDraft r = d.regions.get(k);
            r.ley /= r.cells;
            int best = 0;
            for (int t = 0; t < tally[k].length; t++) {
                if (tally[k][t] > tally[k][best]) {
                    best = t;
                }
            }
            r.terrain = Terrain.values()[best];
        }
    }
}
