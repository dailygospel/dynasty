package dev.dynasty.terrain;

import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Where people would walk if there is no road: across the fields between neighbours whose road goes the long way round, from the
 * road to a hideout, and to a door in the ground. Nobody has laid these ways, so nothing here says that there is one to be seen;
 * that depends on who uses it.
 */
public final class Trails {
    /** Who walks there. */
    public enum Kind {
        /** Neighbours; {@code from} and {@code to} are settlements. */
        SHORTCUT,
        /** Outlaws; {@code from} is the place of interest they live in. */
        HIDEOUT,
        /** Whoever is curious; {@code from} is the place of interest that has the door. */
        DOOR
    }

    /**
     * One way.
     *
     * @param id a name that stays the same for the same land
     * @param kind who walks there
     * @param from where it begins
     * @param to the settlement it ends at; -1 if it ends at a road
     * @param x its course
     * @param z its course
     * @param road where it runs along a road, so that everybody walks on that and nothing beside it is worn
     */
    public record Trail(String id, Kind kind, int from, int to, double[] x, double[] z, boolean[] road) {
        /** @return how long it is, in blocks */
        public double length() {
            double out = 0;
            for (int i = 1; i < x.length; i++) {
                out += Math.hypot(x[i] - x[i - 1], z[i] - z[i - 1]);
            }
            return out;
        }
    }

    /** Edge of a cell in which a way is looked for. */
    private static final int CELL = 12;
    private static final int NEIGHBOURS = 3;
    /** Nobody makes a trail for a longer way than this, or if the road is hardly longer. */
    private static final double FAR = 900;
    private static final double WORTH = 1.4;
    private static final double HIDDEN = 420;
    private static final double[][] STEPS = {{1, 0, 1}, {-1, 0, 1}, {0, 1, 1}, {0, -1, 1}, {1, 1, 1.4142}, {1, -1, 1.4142}, {-1, 1, 1.4142}, {-1, -1, 1.4142}};

    /** Where a road is looked for around somebody who would rather have solid ground under their feet. */
    private static final int[][] ALONG = {{0, 0}, {6, 0}, {-6, 0}, {0, 6}, {0, -6}, {4, 4}, {4, -4}, {-4, 4}, {-4, -4}, {10, 0}, {-10, 0}, {0, 10}, {0, -10}};

    /** Half the width of a trail in full use. */
    private static final double HALF = 1.15;
    private static final int REACH = 4;

    private final List<Trail> all;
    private final Map<Long, int[]> index = new HashMap<>();

    private Trails(List<Trail> all) {
        this.all = List.copyOf(all);
        Map<Long, List<Integer>> in = new HashMap<>();
        for (int t = 0; t < all.size(); t++) {
            Trail way = all.get(t);
            for (int i = 1; i < way.x.length; i++) {
                if (way.road[i] && way.road[i - 1]) {
                    continue;
                }
                int x0 = chunk(Math.min(way.x[i], way.x[i - 1]) - REACH);
                int x1 = chunk(Math.max(way.x[i], way.x[i - 1]) + REACH);
                int z0 = chunk(Math.min(way.z[i], way.z[i - 1]) - REACH);
                int z1 = chunk(Math.max(way.z[i], way.z[i - 1]) + REACH);
                for (int cx = x0; cx <= x1; cx++) {
                    for (int cz = z0; cz <= z1; cz++) {
                        in.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(t << 12 | i);
                    }
                }
            }
        }
        in.forEach((k, v) -> index.put(k, v.stream().mapToInt(Integer::intValue).toArray()));
    }

    /**
     * Looks for all ways in a land. Takes a while, and may be done beside everything else.
     *
     * @param land the land
     * @return its ways
     */
    public static Trails find(LandModel land) {
        List<Trail> out = new ArrayList<>();
        List<SettlementSite> sites = land.map().sites();
        Set<Long> seen = new HashSet<>();
        for (SettlementSite s : sites) {
            sites.stream().filter(o -> o != s && dist(s, o) < FAR).sorted(Comparator.comparingDouble(o -> dist(s, o))).limit(NEIGHBOURS).forEach(o -> {
                SettlementSite a = s.id().value() < o.id().value() ? s : o;
                SettlementSite b = a == s ? o : s;
                if (seen.add((long) a.id().value() << 32 | b.id().value()) && land.byRoad(a.id().value(), b.id().value()) > WORTH * dist(a, b)) {
                    double[][] way = way(land, a.x(), a.z(), (x, z) -> Math.hypot(x - b.x(), z - b.z()), b.x(), b.z(), dist(a, b) * 1.7);
                    if (way != null) {
                        out.add(trail(land, "s/" + a.id().value() + "/" + b.id().value(), Kind.SHORTCUT, a.id().value(), b.id().value(), way));
                    }
                }
            });
        }
        List<PointOfInterest> places = land.map().pointsOfInterest();
        for (int i = 0; i < places.size(); i++) {
            PointOfInterest p = places.get(i);
            if (p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT) {
                toRoad(land, p.x(), p.z(), "h/" + i, Kind.HIDEOUT, i, out);
            }
        }
        for (Delve d : land.delves()) {
            toRoad(land, d.step().x(), d.step().z(), "d/" + d.place(), Kind.DOOR, d.place(), out);
        }
        return new Trails(out);
    }

    private static void toRoad(LandModel land, int x, int z, String id, Kind kind, int from, List<Trail> out) {
        double[] road = land.nearestRoad(x, z);
        if (road == null || Math.hypot(road[0] - x, road[1] - z) > HIDDEN) {
            return;
        }
        double[][] way = way(land, x, z, (a, b) -> Math.hypot(a - road[0], b - road[1]), road[0], road[1], HIDDEN * 1.8);
        if (way != null) {
            out.add(trail(land, id, kind, from, -1, way));
        }
    }

    private static double dist(SettlementSite a, SettlementSite b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    private interface Left {
        double from(double x, double z);
    }

    /** The easiest way on foot; null if there is none that is worth it. Water is walked around, hills cost breath, and nobody leaves a road that goes the right way. */
    private static double[][] way(LandModel land, double fromX, double fromZ, Left left, double toX, double toZ, double most) {
        record Cell(int x, int z) {
        }

        record Open(Cell at, double cost, double all) {
        }
        Map<Cell, Double> best = new HashMap<>();
        Map<Cell, Cell> before = new HashMap<>();
        Map<Cell, int[]> lie = new HashMap<>();
        PriorityQueue<Open> open = new PriorityQueue<>(Comparator.comparingDouble(Open::all).thenComparingInt(o -> o.at.x).thenComparingInt(o -> o.at.z));
        Cell start = new Cell(0, 0);
        best.put(start, 0.0);
        open.add(new Open(start, 0, left.from(fromX, fromZ)));
        lie.put(start, new int[] {land.lie((int) fromX, (int) fromZ)[0], 0, 0});
        while (!open.isEmpty()) {
            Open now = open.poll();
            double x = fromX + now.at.x * CELL;
            double z = fromZ + now.at.z * CELL;
            if (now.cost > best.get(now.at)) {
                continue;
            }
            if (left.from(x, z) < CELL * 0.8) {
                List<double[]> back = new ArrayList<>();
                back.add(new double[] {toX, toZ});
                for (Cell c = before.get(now.at); c != null; c = before.get(c)) {
                    back.add(new double[] {fromX + c.x * CELL, fromZ + c.z * CELL});
                }
                if (back.size() == 1) {
                    back.add(new double[] {fromX, fromZ});
                }
                return smooth(back.reversed());
            }
            for (double[] s : STEPS) {
                Cell to = new Cell(now.at.x + (int) s[0], now.at.z + (int) s[1]);
                int tx = (int) Math.round(fromX + to.x * CELL);
                int tz = (int) Math.round(fromZ + to.z * CELL);
                int[] there = lie.computeIfAbsent(to, k -> land.lie(tx, tz));
                if (there[1] != 0) {
                    continue;
                }
                double climb = Math.abs(there[0] - lie.get(now.at)[0]) / (CELL * s[2]);
                if (climb > 0.8) {
                    continue;
                }
                double cost = now.cost + CELL * s[2] * (there[2] != 0 ? 0.75 : 1 + 4 * climb * climb + 1.5 * climb);
                if (cost < best.getOrDefault(to, Double.MAX_VALUE)) {
                    double guess = cost + 0.75 * left.from(tx, tz);
                    if (guess < most) {
                        best.put(to, cost);
                        before.put(to, now.at);
                        open.add(new Open(to, cost, guess));
                    }
                }
            }
        }
        return null;
    }

    /** Feet cut corners: twice a third off each. */
    private static double[][] smooth(List<double[]> pts) {
        List<double[]> now = pts;
        for (int pass = 0; pass < 3; pass++) {
            List<double[]> next = new ArrayList<>();
            next.add(now.getFirst());
            for (int i = 1; i < now.size(); i++) {
                double[] a = now.get(i - 1);
                double[] b = now.get(i);
                if (i > 1) {
                    next.add(new double[] {a[0] * 0.72 + b[0] * 0.28, a[1] * 0.72 + b[1] * 0.28});
                }
                if (i < now.size() - 1) {
                    next.add(new double[] {a[0] * 0.28 + b[0] * 0.72, a[1] * 0.28 + b[1] * 0.72});
                }
            }
            next.add(now.getLast());
            now = next;
            if (now.size() > 1500) {
                break;
            }
        }
        // Points that lie close together say nothing new.
        List<double[]> out = new ArrayList<>();
        for (double[] p : now) {
            if (out.isEmpty() || Math.hypot(p[0] - out.getLast()[0], p[1] - out.getLast()[1]) > 2.5) {
                out.add(p);
            }
        }
        return new double[][] {out.stream().mapToDouble(p -> p[0]).toArray(), out.stream().mapToDouble(p -> p[1]).toArray()};
    }

    private static Trail trail(LandModel land, String id, Kind kind, int from, int to, double[][] way) {
        boolean[] road = new boolean[way[0].length];
        for (int i = 0; i < road.length; i++) {
            int x = (int) Math.floor(way[0][i]);
            int z = (int) Math.floor(way[1][i]);
            for (int[] at : ALONG) {
                road[i] |= land.lie(x + at[0], z + at[1])[2] != 0;
            }
        }
        return new Trail(id, kind, from, to, way[0], way[1], road);
    }

    private static int chunk(double at) {
        return Math.floorDiv((int) Math.floor(at), 16);
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xffffffffL;
    }

    /** @return every way there is */
    public List<Trail> all() {
        return all;
    }

    /**
     * @param cx chunk x
     * @param cz chunk z
     * @return whether one of them comes through this chunk
     */
    public boolean cross(int cx, int cz) {
        return index.containsKey(key(cx, cz));
    }

    /**
     * What all the ways through a chunk have done to it.
     *
     * @param cx chunk x
     * @param cz chunk z
     * @param use how much each way is used, from 0 to 1, by its position in {@link #all()}
     * @return wear of each column from 0 to 1, z times 16 plus x; null if there is none
     */
    public float[] wear(int cx, int cz, double[] use) {
        int[] here = index.get(key(cx, cz));
        if (here == null || Arrays.stream(here).noneMatch(k -> use[k >> 12] > 0)) {
            return null;
        }
        float[] out = new float[256];
        for (int o = 0; o < 256; o++) {
            double x = cx * 16 + (o & 15) + 0.5;
            double z = cz * 16 + (o >> 4) + 0.5;
            // Nobody walks a line, and no two people the same one.
            double wx = x + 1.3 * Math.sin(z * 0.11 + 0.7 * Math.sin(x * 0.05));
            double wz = z + 1.3 * Math.sin(x * 0.12 + 0.9 * Math.sin(z * 0.045));
            for (int k : here) {
                double used = use[k >> 12];
                Trail t = all.get(k >> 12);
                int i = k & 0xfff;
                double ex = t.x[i] - t.x[i - 1];
                double ez = t.z[i] - t.z[i - 1];
                double at = Math.clamp(((wx - t.x[i - 1]) * ex + (wz - t.z[i - 1]) * ez) / Math.max(1e-9, ex * ex + ez * ez), 0.0, 1.0);
                double d = Math.hypot(wx - t.x[i - 1] - at * ex, wz - t.z[i - 1] - at * ez);
                double w = used * Math.clamp(1 - (d - HALF) / 1.4, 0.0, 1.0);
                out[o] = Math.max(out[o], (float) w);
            }
        }
        return out;
    }
}
