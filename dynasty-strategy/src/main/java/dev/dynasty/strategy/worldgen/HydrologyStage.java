package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Terrain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Stage 4: routes rain to the sea. Priority-flood gives every land cell a downhill path, deep hollows become lakes,
 * and the busiest paths are carved into river valleys.
 */
final class HydrologyStage {
    /** Rain-weighted catchment (cells) at which a stream becomes a mapped river. */
    private static final double RIVER = 900;
    private static final double LAKE_DEPTH = 2.5;
    private static final int LAKE_CELLS = 30;

    private HydrologyStage() {
    }

    static void run(Draft d) {
        SplittableRandom rng = d.streams.stream("worldgen/hydrology");
        MapGrid g = d.grid;
        int[] order = new int[g.count()];
        int[] down = new int[g.count()];
        double[] fill = new double[g.count()];
        int land = flood(d, rng, order, down, fill);
        lakes(d, fill);
        for (int k = land - 1; k >= 0; k--) {
            int i = order[k];
            d.flow[i] += 0.35 + 1.3 * d.moisture[i];
            d.flow[down[i]] += d.flow[i];
        }
        trace(d, order, down, land, rng);
    }

    /** Barnes' priority-flood; returns the number of land cells, listed in {@code order} from sea to source. */
    private static int flood(Draft d, SplittableRandom rng, int[] order, int[] down, double[] fill) {
        MapGrid g = d.grid;
        Noise jitter = new Noise(rng);
        Arrays.fill(down, -1);
        boolean[] seen = new boolean[g.count()];
        CellQueue q = new CellQueue();
        for (int i = 0; i < g.count(); i++) {
            if (!d.isLand(i)) {
                seen[i] = true;
                fill[i] = Draft.SEA;
                for (int k = 0; k < 8; k++) {
                    int j = g.neighbour(i, k);
                    if (j >= 0 && d.isLand(j)) {
                        q.add(Draft.SEA, i);
                        break;
                    }
                }
            }
        }
        int n = g.cells();
        int count = 0;
        while (!q.isEmpty()) {
            int i = q.poll();
            if (d.isLand(i)) {
                order[count++] = i;
            }
            for (int k = 0; k < 8; k++) {
                int j = g.neighbour(i, k);
                if (j >= 0 && !seen[j]) {
                    seen[j] = true;
                    down[j] = i;
                    // A little roughness makes channels on flat ground meander instead of running dead straight.
                    double rough = 4.5 * (1 + 0.7 * jitter.fbm(j % n / 9.0, (double) (j / n) / 9.0, 3)
                            + 0.3 * jitter.at(j % n / 2.6 + 90, (double) (j / n) / 2.6));
                    fill[j] = Math.max(d.height[j] + rough, fill[i] + 0.002);
                    q.add(fill[j], j);
                }
            }
        }
        return count;
    }

    private static void lakes(Draft d, double[] fill) {
        MapGrid g = d.grid;
        boolean[] seen = new boolean[g.count()];
        for (int s = 0; s < g.count(); s++) {
            if (seen[s] || !hollow(d, fill, s)) {
                continue;
            }
            List<Integer> body = new ArrayList<>();
            body.add(s);
            seen[s] = true;
            double level = fill[s];
            for (int p = 0; p < body.size(); p++) {
                level = Math.min(level, fill[body.get(p)]);
                for (int k = 0; k < 8; k += 2) {
                    int j = g.neighbour(body.get(p), k);
                    if (j >= 0 && !seen[j] && hollow(d, fill, j)) {
                        seen[j] = true;
                        body.add(j);
                    }
                }
            }
            for (int i : body) {
                if (body.size() >= LAKE_CELLS) {
                    d.terrain[i] = Terrain.LAKE;
                    d.height[i] = Math.min(d.height[i], level - 3);
                    d.water[i] = level;
                } else {
                    d.height[i] = Math.max(d.height[i], level - 4.5);
                }
            }
        }
    }

    private static boolean hollow(Draft d, double[] fill, int i) {
        return d.isLand(i) && fill[i] - d.height[i] > LAKE_DEPTH + 4.5;
    }

    private static void trace(Draft d, int[] order, int[] down, int land, SplittableRandom rng) {
        MapGrid g = d.grid;
        double[] surface = new double[g.count()];
        Arrays.fill(surface, Draft.SEA);
        // Sea to source: each channel cell sits at or above the one it drains into.
        for (int k = 0; k < land; k++) {
            int i = order[k];
            if (d.flow[i] >= RIVER && d.mainland[i]) {
                d.river[i] = true;
                double level = d.terrain[i] == Terrain.LAKE ? d.water[i] : d.height[i] - 1.5;
                surface[i] = Math.max(surface[down[i]], level);
            }
        }
        boolean[] fed = new boolean[g.count()];
        for (int i = 0; i < g.count(); i++) {
            if (d.river[i] && d.river[down[i]]) {
                fed[down[i]] = true;
            }
        }
        boolean[] done = new boolean[g.count()];
        // Source cells with the longest catchment first, so main stems are whole and tributaries end on them.
        List<Integer> sources = new ArrayList<>();
        double[] length = new double[g.count()];
        for (int k = 0; k < land; k++) {
            int i = order[k];
            length[i] = length[down[i]] + 1;
            if (d.river[i] && !fed[i]) {
                sources.add(i);
            }
        }
        sources.sort((a, b) -> length[a] != length[b] ? Double.compare(length[b], length[a]) : Integer.compare(a, b));
        for (int s : sources) {
            List<River.Point> pts = new ArrayList<>();
            int i = s;
            while (true) {
                boolean end = !d.river[i] || done[i];
                int jx = end ? 0 : rng.nextInt(-4, 5);
                int jz = end ? 0 : rng.nextInt(-4, 5);
                double width = Math.clamp(0.105 * Math.sqrt(d.flow[i] * 3), 3.0, 26.0);
                pts.add(new River.Point(g.toBlock(i % g.cells()) + jx, g.toBlock(i / g.cells()) + jz, surface[i], width));
                if (end) {
                    break;
                }
                done[i] = true;
                i = down[i];
            }
            if (pts.size() >= 8) {
                d.rivers.add(new River(pts));
            } else {
                unmark(d, s, down, pts.size() - 1);
            }
        }
        for (int i = 0; i < g.count(); i++) {
            if (!d.isLand(i)) {
                d.water[i] = Draft.SEA;
            } else if (d.river[i] && d.terrain[i] != Terrain.LAKE) {
                d.water[i] = surface[i];
            }
        }
        carve(d, surface);
        thicken(d, down);
    }

    private static void unmark(Draft d, int from, int[] down, int cells) {
        int i = from;
        for (int k = 0; k < cells; k++) {
            d.river[i] = false;
            i = down[i];
        }
    }

    /** Lowers channels below their surface and eases the banks into a shallow valley. */
    private static void carve(Draft d, double[] surface) {
        MapGrid g = d.grid;
        double[] cap = new double[g.count()];
        Arrays.fill(cap, Double.MAX_VALUE);
        for (int i = 0; i < g.count(); i++) {
            if (!d.river[i] || d.terrain[i] == Terrain.LAKE) {
                continue;
            }
            cap[i] = Math.min(cap[i], surface[i] - 2);
            int cx = i % g.cells();
            int cz = i / g.cells();
            for (int dz = -4; dz <= 4; dz++) {
                for (int dx = -4; dx <= 4; dx++) {
                    if ((dx != 0 || dz != 0) && g.contains(cx + dx, cz + dz)) {
                        double r = Math.sqrt(dx * dx + dz * dz);
                        int j = g.index(cx + dx, cz + dz);
                        cap[j] = Math.min(cap[j], surface[i] + 1 + 2.2 * r * r);
                    }
                }
            }
        }
        for (int i = 0; i < g.count(); i++) {
            if (d.isLand(i) && d.terrain[i] != Terrain.LAKE) {
                d.height[i] = Math.min(d.height[i], cap[i]);
            }
        }
    }

    /** Makes the river mask 4-connected, so no diagonal road step can slip across a river without a bridge. */
    private static void thicken(Draft d, int[] down) {
        MapGrid g = d.grid;
        boolean[] extra = new boolean[g.count()];
        for (int i = 0; i < g.count(); i++) {
            if (d.river[i]) {
                int j = down[i];
                int dx = j % g.cells() - i % g.cells();
                int dz = j / g.cells() - i / g.cells();
                if (dx != 0 && dz != 0) {
                    extra[i + dx] = d.isLand(i + dx);
                }
            }
        }
        for (int i = 0; i < g.count(); i++) {
            d.river[i] |= extra[i];
        }
    }
}
