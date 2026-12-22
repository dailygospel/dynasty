package dev.dynasty.terrain;

import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.MapGrid;
import dev.dynasty.strategy.worldgen.River;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Rivers and lakes at block resolution. River courses become smooth curves whose water steps down in whole blocks:
 * single-block riffles on gentle ground, pools and falls where the land is steep.
 */
final class Waterways {
    /** Sea surface plane. */
    static final int SEA = 63;
    private static final double SPACING = 2;

    final double[] x;
    final double[] z;
    final double[] half;
    /** Water surface plane per sample. */
    final int[] level;
    final SampleIndex index;
    private final Spline lakeMask;
    private final short[] lakeLevel;
    private final MapGrid grid;

    Waterways(ContinentMap map) {
        grid = map.grid();
        int n = grid.cells();
        float[] mask = new float[grid.count()];
        lakeLevel = new short[grid.count()];
        lakes(map, mask);
        lakeMask = new Spline(n, mask);

        List<double[]> samples = new ArrayList<>();
        List<int[]> spans = new ArrayList<>();
        for (River r : map.rivers()) {
            int from = samples.size();
            curve(joined(r.points()), samples);
            spans.add(new int[] {from, samples.size()});
        }
        int count = samples.size();
        x = new double[count];
        z = new double[count];
        half = new double[count];
        level = new int[count];
        for (int i = 0; i < count; i++) {
            double[] s = samples.get(i);
            x[i] = s[0];
            z[i] = s[1];
            half[i] = Math.max(1.6, s[3] / 2);
        }
        for (int k = 0; k < spans.size(); k++) {
            terrace(samples, spans, k);
        }
        double[] reach = new double[count];
        for (int i = 0; i < count; i++) {
            reach[i] = influence(half[i]);
        }
        index = new SampleIndex(map.settings().size(), x, z, reach);
    }

    static double influence(double half) {
        return half + 14;
    }

    /** A river that rises beside a lake starts in it. */
    private List<River.Point> joined(List<River.Point> p) {
        River.Point s = p.get(0);
        if (lakeAt(s.x(), s.z()) > 0.5) {
            return p;
        }
        for (int r = 8; r <= 48; r += 8) {
            for (int k = 0; k < 16; k++) {
                int px = s.x() + (int) Math.round(r * StrictMath.cos(k * Math.PI / 8));
                int pz = s.z() + (int) Math.round(r * StrictMath.sin(k * Math.PI / 8));
                if (lakeAt(px, pz) > 0.7 && lakeLevelAt(px, pz) + 1 >= s.surfaceY()) {
                    List<River.Point> out = new ArrayList<>(p);
                    out.add(0, new River.Point(px, pz, lakeLevelAt(px, pz), s.width()));
                    return out;
                }
            }
        }
        return p;
    }

    /** Uniform cubic B-spline through the course, anchored at both ends, sampled every couple of blocks. */
    private static void curve(List<River.Point> p, List<double[]> out) {
        int n = p.size();
        for (int i = 0; i < n - 1; i++) {
            River.Point a = p.get(Math.max(0, i - 1));
            River.Point b = p.get(i);
            River.Point c = p.get(i + 1);
            River.Point d = p.get(Math.min(n - 1, i + 2));
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(c.x() - b.x(), c.z() - b.z()) / SPACING));
            for (int s = 0; s < steps; s++) {
                double t = (double) s / steps;
                double w0 = (1 - t) * (1 - t) * (1 - t) / 6;
                double w1 = (3 * t * t * t - 6 * t * t + 4) / 6;
                double w3 = t * t * t / 6;
                double w2 = 1 - w0 - w1 - w3;
                double px = a.x() * w0 + b.x() * w1 + c.x() * w2 + d.x() * w3;
                double pz = a.z() * w0 + b.z() * w1 + c.z() * w2 + d.z() * w3;
                out.add(new double[] {px, pz, b.surfaceY() + (c.surfaceY() - b.surfaceY()) * t,
                        b.width() + (c.width() - b.width()) * t});
            }
        }
        River.Point e = p.get(n - 1);
        out.add(new double[] {e.x(), e.z(), e.surfaceY(), e.width()});
    }

    private void terrace(List<double[]> s, List<int[]> spans, int river) {
        int from = spans.get(river)[0];
        int to = spans.get(river)[1];
        int floor = mouth(s, spans, river, to - 1);
        for (int i = to - 1; i >= from; i--) {
            double surface = s.get(i)[2];
            int lake = lakeAt(x[i], z[i]) > 0.5 ? lakeLevelAt(x[i], z[i]) : 0;
            int up = Math.max(from, i - 10);
            int down = Math.min(to - 1, i + 10);
            double grade = (s.get(up)[2] - s.get(down)[2]) / Math.max(1, (down - up) * SPACING);
            int step = grade > 0.32 ? 5 : grade > 0.12 ? 3 : 1;
            int y = Math.floorDiv((int) Math.floor(surface + 1e-6), step) * step;
            floor = Math.max(floor, Math.max(lake, Math.max(SEA, y)));
            level[i] = floor;
        }
    }

    /** Water plane the river empties into: the sea, a lake, or the main stem it joins. */
    private int mouth(List<double[]> s, List<int[]> spans, int river, int last) {
        double best = 24 * 24;
        int out = SEA;
        for (int k = 0; k < river; k++) {
            for (int i = spans.get(k)[0]; i < spans.get(k)[1]; i++) {
                double dx = x[i] - s.get(last)[0];
                double dz = z[i] - s.get(last)[1];
                double q = dx * dx + dz * dz;
                if (q < best) {
                    best = q;
                    out = level[i];
                }
            }
        }
        return out;
    }

    private void lakes(ContinentMap map, float[] mask) {
        int n = grid.cells();
        byte[] terrain = map.grids().terrain();
        short[] water = map.grids().water();
        int[] queue = new int[grid.count()];
        int tail = 0;
        byte[] dist = new byte[grid.count()];
        Arrays.fill(dist, (byte) -1);
        for (int i = 0; i < mask.length; i++) {
            if (terrain[i] == Terrain.LAKE.ordinal()) {
                mask[i] = 1;
                lakeLevel[i] = (short) Math.floorDiv(water[i], ContinentMap.HEIGHT_SCALE);
                dist[i] = 0;
                queue[tail++] = i;
            }
        }
        // Shore cells need to know the level of the lake they border.
        for (int head = 0; head < tail; head++) {
            int i = queue[head];
            if (dist[i] >= 4) {
                continue;
            }
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int cx = i % n + dx;
                    int cz = i / n + dz;
                    if (grid.contains(cx, cz) && dist[grid.index(cx, cz)] < 0) {
                        int j = grid.index(cx, cz);
                        dist[j] = (byte) (dist[i] + 1);
                        lakeLevel[j] = lakeLevel[i];
                        queue[tail++] = j;
                    }
                }
            }
        }
    }

    /** @return how firmly a column belongs to a lake: above one half is water */
    double lakeAt(double bx, double bz) {
        return lakeLevelAt(bx, bz) == 0 ? 0 : lakeMask.at(bx, bz);
    }

    int lakeLevelAt(double bx, double bz) {
        return lakeLevel[grid.index(grid.toCell((int) Math.floor(bx)), grid.toCell((int) Math.floor(bz)))];
    }
}
