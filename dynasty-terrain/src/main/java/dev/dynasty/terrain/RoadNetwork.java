package dev.dynasty.terrain;

import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Road;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.ToDoubleFunction;

/**
 * Every road as one graph of closely spaced samples with a smooth course and a grade a loaded cart could climb.
 * Roads that share a stretch on the strategic map share the same samples here.
 */
final class RoadNetwork {
    /** Steepest grade. Low enough that neighbouring columns never differ by more than one block. */
    static final double GRADE = 0.36;
    static final int REACH = 26;
    private static final double SPACING = 3;

    final double[] x;
    final double[] z;
    /** Height of the road surface. */
    final double[] y;
    final Road.Kind[] kind;
    final SampleIndex index;
    /** Sample at the heart of each settlement, by settlement id. */
    final int[] centre;
    final int[][] links;

    private static final class Node {
        double x;
        double z;
        Road.Kind kind = Road.Kind.TRACK;
        boolean pinned;
        final List<Node> links = new ArrayList<>();

        Node(double x, double z) {
            this.x = x;
            this.z = z;
        }
    }

    /** @param layout edition of the plans, see {@link LandModel#LAYOUT}: from the fifth on roads keep off the ground of settlements */
    RoadNetwork(ContinentMap map, List<SiteFrame> sites, Relief relief, Waterways water, int layout) {
        List<Node> nodes = strategic(map, sites);
        Node[] centres = new Node[sites.size()];
        for (SiteFrame f : sites) {
            centres[f.info().site().id().value()] = enter(nodes, f);
        }
        soften(nodes);
        List<double[]> pts = new ArrayList<>();
        List<Road.Kind> kinds = new ArrayList<>();
        List<int[]> edges = new ArrayList<>();
        Map<Node, Integer> hub = sample(nodes, pts, kinds, edges);

        int n = pts.size();
        x = new double[n];
        z = new double[n];
        kind = kinds.toArray(Road.Kind[]::new);
        for (int i = 0; i < n; i++) {
            x[i] = pts.get(i)[0];
            z[i] = pts.get(i)[1];
        }
        links = adjacency(n, edges);
        centre = new int[centres.length];
        for (int i = 0; i < centres.length; i++) {
            centre[i] = hub.get(centres[i]);
        }
        y = layout >= 5 ? grade(sites, relief, water, bounds(sites)) : grade(sites, relief, water, null);
        double[] reach = new double[n];
        Arrays.fill(reach, REACH);
        index = new SampleIndex(map.settings().size(), x, z, reach);
    }

    static double halfWidth(Road.Kind k) {
        return switch (k) {
            case HIGHWAY -> 3.4;
            case ROAD -> 2.5;
            case TRACK -> 1.7;
        };
    }

    /** Length of the shortest way along the roads from the heart of one settlement to that of another. */
    double length(int from, int to) {
        double[] best = new double[x.length];
        Arrays.fill(best, Double.MAX_VALUE);
        PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[1], b[1]));
        best[centre[from]] = 0;
        open.add(new double[] {centre[from], 0});
        while (!open.isEmpty()) {
            double[] now = open.poll();
            int i = (int) now[0];
            if (i == centre[to]) {
                return now[1];
            }
            if (now[1] > best[i]) {
                continue;
            }
            for (int j : links[i]) {
                double d = now[1] + Math.hypot(x[j] - x[i], z[j] - z[i]);
                if (d < best[j]) {
                    best[j] = d;
                    open.add(new double[] {j, d});
                }
            }
        }
        return Double.MAX_VALUE;
    }

    private static List<Node> strategic(ContinentMap map, List<SiteFrame> sites) {
        Map<Road.Point, Node> byCell = new LinkedHashMap<>();
        for (Road r : map.roads()) {
            Node prev = null;
            for (Road.Point p : r.points()) {
                Node n = byCell.computeIfAbsent(p, q -> new Node(q.x(), q.z()));
                if (r.kind().ordinal() < n.kind.ordinal()) {
                    n.kind = r.kind();
                }
                if (prev != null && prev != n) {
                    join(prev, n);
                }
                prev = n;
            }
        }
        for (SiteFrame f : sites) {
            Node c = byCell.computeIfAbsent(new Road.Point(f.x(), f.z()), q -> new Node(q.x(), q.z()));
            c.pinned = true;
        }
        return new ArrayList<>(byCell.values());
    }

    private static void join(Node a, Node b) {
        if (a != b && !a.links.contains(b)) {
            a.links.add(b);
            b.links.add(a);
        }
    }

    private static void unlink(Node a) {
        for (Node b : a.links) {
            b.links.remove(a);
        }
        a.links.clear();
    }

    /** Leads every road that reaches a walled settlement around the walls to a gate. Returns the centre node. */
    private static Node enter(List<Node> nodes, SiteFrame f) {
        if (f.ring() == 0) {
            return nodes.stream().filter(n -> n.pinned && n.x == f.x() && n.z == f.z()).findFirst().orElseThrow();
        }
        double r2 = (double) f.ring() * f.ring();
        List<Node> inside = nodes.stream().filter(n -> sq(n.x - f.x()) + sq(n.z - f.z()) < r2).toList();
        List<Node> crossings = new ArrayList<>();
        for (Node in : inside) {
            for (Node out : in.links) {
                if (!inside.contains(out)) {
                    double lo = 0;
                    double hi = 1;
                    for (int k = 0; k < 24; k++) {
                        double t = (lo + hi) / 2;
                        if (sq(in.x + (out.x - in.x) * t - f.x()) + sq(in.z + (out.z - in.z) * t - f.z()) < r2) {
                            lo = t;
                        } else {
                            hi = t;
                        }
                    }
                    Node c = new Node(in.x + (out.x - in.x) * hi, in.z + (out.z - in.z) * hi);
                    c.kind = Road.Kind.values()[Math.max(in.kind.ordinal(), out.kind.ordinal())];
                    c.pinned = true;
                    c.links.add(out);
                    crossings.add(c);
                }
            }
        }
        inside.forEach(RoadNetwork::unlink);
        nodes.removeAll(inside);
        for (Node c : crossings) {
            c.links.get(0).links.add(c);
            nodes.add(c);
        }
        Node centre = new Node(f.x(), f.z());
        centre.pinned = true;
        centre.kind = Road.Kind.HIGHWAY;
        nodes.add(centre);
        List<Node> gates = new ArrayList<>();
        for (GroundPlan.Way way : f.ways()) {
            Node prev = centre;
            for (int[] p : way.street().reversed()) {
                Node n = gateNode(nodes, f, p[0], p[1]);
                join(prev, n);
                prev = n;
            }
            gates.add(prev);
        }
        Node[] approaches = new Node[gates.size()];
        for (Node c : crossings) {
            around(nodes, f, c, gates, approaches);
        }
        return centre;
    }

    private static Node gateNode(List<Node> nodes, SiteFrame f, int dx, int dz) {
        Node g = new Node(f.x() + dx, f.z() + dz);
        g.pinned = true;
        g.kind = f.gates() == 0b1111 ? Road.Kind.HIGHWAY : Road.Kind.ROAD;
        nodes.add(g);
        return g;
    }

    /** Follows the ring from a crossing to the nearest gate. */
    private static void around(List<Node> nodes, SiteFrame f, Node c, List<Node> gates, Node[] approaches) {
        double at = StrictMath.atan2(c.z - f.z(), c.x - f.x());
        double turn = 0;
        int best = -1;
        for (int i = 0; i < gates.size(); i++) {
            int[] out = outside(f, i);
            double d = StrictMath.atan2(out[1], out[0]) - at;
            d -= 2 * Math.PI * Math.rint(d / (2 * Math.PI));
            if (best < 0 || Math.abs(d) < Math.abs(turn)) {
                best = i;
                turn = d;
            }
        }
        int steps = (int) (Math.abs(turn) * f.ring() / 9);
        Node prev = c;
        for (int k = 1; k < steps; k++) {
            double a = at + turn * k / steps;
            Node n = new Node(f.x() + f.ring() * StrictMath.cos(a), f.z() + f.ring() * StrictMath.sin(a));
            n.kind = c.kind;
            n.pinned = true;
            nodes.add(n);
            join(prev, n);
            prev = n;
        }
        // Roads that share a gate share the approach to it; gates nobody uses get none.
        if (approaches[best] == null) {
            int[] out = outside(f, best);
            approaches[best] = gateNode(nodes, f, out[0], out[1]);
            join(gates.get(best), approaches[best]);
        }
        join(prev, approaches[best]);
    }

    /** Where the road that runs straight out of a gate meets the one around the walls. */
    private static int[] outside(SiteFrame f, int gate) {
        GroundPlan.Way way = f.ways().get(gate);
        int depth = (int) Math.round(Math.sqrt(sq(f.ring()) - sq(way.along())));
        return GroundPlan.spin(way.along(), depth, way.side());
    }

    private static double sq(double v) {
        return v * v;
    }

    /** Takes the stair-steps out of grid-bound courses. */
    private static void soften(List<Node> nodes) {
        for (int pass = 0; pass < 2; pass++) {
            double[][] to = new double[nodes.size()][];
            for (int i = 0; i < to.length; i++) {
                Node n = nodes.get(i);
                if (n.links.size() == 2 && !n.pinned) {
                    Node a = n.links.get(0);
                    Node b = n.links.get(1);
                    to[i] = new double[] {(a.x + 2 * n.x + b.x) / 4, (a.z + 2 * n.z + b.z) / 4};
                }
            }
            for (int i = 0; i < to.length; i++) {
                if (to[i] != null) {
                    nodes.get(i).x = to[i][0];
                    nodes.get(i).z = to[i][1];
                }
            }
        }
    }

    /**
     * Bends the road through each simple node as a quadratic curve between the midpoints of its links, and runs
     * junction arms straight to their node.
     */
    private static Map<Node, Integer> sample(List<Node> nodes, List<double[]> pts, List<Road.Kind> kinds, List<int[]> edges) {
        Map<Node, Integer> hub = new HashMap<>();
        Map<Node, Map<Node, Integer>> middle = new HashMap<>();
        for (Node n : nodes) {
            for (Node m : n.links) {
                if (!middle.getOrDefault(n, Map.of()).containsKey(m)) {
                    int id = add(pts, kinds, (n.x + m.x) / 2, (n.z + m.z) / 2, lesser(n.kind, m.kind));
                    middle.computeIfAbsent(n, k -> new HashMap<>()).put(m, id);
                    middle.computeIfAbsent(m, k -> new HashMap<>()).put(n, id);
                }
            }
        }
        for (Node n : nodes) {
            if (n.links.size() == 2 && !n.pinned) {
                int a = middle.get(n).get(n.links.get(0));
                int b = middle.get(n).get(n.links.get(1));
                run(pts, kinds, edges, a, b, n.x, n.z, n.kind);
            } else {
                int id = add(pts, kinds, n.x, n.z, n.kind);
                hub.put(n, id);
                for (Node m : n.links) {
                    int e = middle.get(n).get(m);
                    double[] p = pts.get(e);
                    run(pts, kinds, edges, id, e, (n.x + p[0]) / 2, (n.z + p[1]) / 2, lesser(n.kind, m.kind));
                }
            }
        }
        return hub;
    }

    private static Road.Kind lesser(Road.Kind a, Road.Kind b) {
        return a.ordinal() > b.ordinal() ? a : b;
    }

    private static int add(List<double[]> pts, List<Road.Kind> kinds, double px, double pz, Road.Kind k) {
        pts.add(new double[] {px, pz});
        kinds.add(k);
        return pts.size() - 1;
    }

    private static void run(List<double[]> pts, List<Road.Kind> kinds, List<int[]> edges, int a, int b, double cx, double cz,
                            Road.Kind k) {
        double[] p = pts.get(a);
        double[] q = pts.get(b);
        double length = Math.hypot(p[0] - cx, p[1] - cz) + Math.hypot(q[0] - cx, q[1] - cz);
        int steps = Math.max(1, (int) Math.ceil(length / SPACING));
        int prev = a;
        for (int s = 1; s < steps; s++) {
            double t = (double) s / steps;
            double u = 1 - t;
            int id = add(pts, kinds, u * u * p[0] + 2 * u * t * cx + t * t * q[0], u * u * p[1] + 2 * u * t * cz + t * t * q[1], k);
            edges.add(new int[] {prev, id});
            prev = id;
        }
        edges.add(new int[] {prev, b});
    }

    private static int[][] adjacency(int n, List<int[]> edges) {
        int[] degree = new int[n];
        edges.forEach(e -> {
            degree[e[0]]++;
            degree[e[1]]++;
        });
        int[][] out = new int[n][];
        for (int i = 0; i < n; i++) {
            out[i] = new int[degree[i]];
        }
        edges.forEach(e -> {
            out[e[0]][--degree[e[0]]] = e[1];
            out[e[1]][--degree[e[1]]] = e[0];
        });
        return out;
    }

    /** Lowest and highest a road may run without pulling the level ground of a settlement up or down with it. */
    private double[][] bounds(List<SiteFrame> sites) {
        double[] low = new double[x.length];
        double[] high = new double[x.length];
        Arrays.fill(low, Double.NaN);
        Arrays.fill(high, Double.NaN);
        for (int i = 0; i < x.length; i++) {
            double least = Double.MAX_VALUE;
            for (SiteFrame f : sites) {
                double beyond = Math.sqrt(sq(x[i] - f.x()) + sq(z[i] - f.z())) - f.plateau();
                if (beyond < least && beyond < REACH + 6) {
                    least = beyond;
                    // Embankments and cuttings are steeper than this, so that they end where the level ground begins.
                    double give = 0.6 * Math.max(0, beyond - 4);
                    low[i] = f.groundY() - give;
                    high[i] = f.groundY() + give;
                }
            }
        }
        return new double[][] {low, high};
    }

    private double[] grade(List<SiteFrame> sites, Relief relief, Waterways water, double[][] bounds) {
        int n = x.length;
        double[] ground = new double[n];
        double[] low = new double[n];
        double[] fixed = new double[n];
        Arrays.fill(fixed, Double.NaN);
        for (int i = 0; i < n; i++) {
            ground[i] = Math.max(Waterways.SEA + 1.2, relief.at((int) Math.floor(x[i]), (int) Math.floor(z[i])));
            low[i] = clearance(x[i], z[i], water);
            for (SiteFrame f : sites) {
                if (sq(x[i] - f.x()) + sq(z[i] - f.z()) <= sq(f.plateau())) {
                    fixed[i] = f.groundY();
                }
            }
        }
        for (int pass = 0; pass < 8; pass++) {
            ground = average(ground);
        }
        double[] eased = ground;
        double[] over = envelope(i -> eased[i], 1);
        double[] under = envelope(i -> eased[i], -1);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            out[i] = (over[i] + under[i]) / 2;
        }
        for (int pass = 0; pass < 6; pass++) {
            out = average(out);
        }
        if (bounds != null) {
            return meet(out, fixed, bounds, low);
        }
        double[] siteHigh = envelope(i -> fixed[i], -1);
        double[] siteLow = envelope(i -> fixed[i], 1);
        double[] bridge = envelope(i -> low[i], 1);
        for (int i = 0; i < n; i++) {
            out[i] = Math.max(siteLow[i], Math.min(siteHigh[i], out[i]));
            out[i] = Math.max(out[i], bridge[i]);
        }
        return out;
    }

    /**
     * Brings the roads to the settlements. Where two of these lie closer together than their heights allow, the road between
     * them climbs evenly and as steeply as it must; it never passes through either above or below its streets.
     */
    private double[] meet(double[] free, double[] fixed, double[][] bounds, double[] banks) {
        double[] high = envelope(i -> bounds[1][i], -1, fixed);
        double[] low = envelope(i -> bounds[0][i], 1, fixed);
        double[] bridge = envelope(i -> banks[i], 1, fixed);
        double[] out = new double[free.length];
        List<Integer> torn = new ArrayList<>();
        for (int i = 0; i < out.length; i++) {
            if (!Double.isNaN(fixed[i])) {
                out[i] = fixed[i];
            } else if (low[i] > high[i] + 1e-9) {
                torn.add(i);
                out[i] = (low[i] + high[i]) / 2;
            } else {
                out[i] = Math.max(low[i], Math.min(high[i], free[i]));
            }
        }
        double most = 1;
        for (int pass = 0; pass < 20000 && most > 1e-4; pass++) {
            most = 0;
            for (int i : torn) {
                double sum = 0;
                double weight = 0;
                for (int j : links[i]) {
                    double w = 1 / Math.max(0.1, Math.hypot(x[j] - x[i], z[j] - z[i]));
                    sum += w * out[j];
                    weight += w;
                }
                // Overshooting gets there in far fewer rounds.
                double to = out[i] + 1.9 * (sum / weight - out[i]);
                most = Math.max(most, Math.abs(to - out[i]));
                out[i] = to;
            }
        }
        for (int i = 0; i < out.length; i++) {
            if (Double.isNaN(fixed[i])) {
                out[i] = Math.max(out[i], bridge[i]);
            }
        }
        return out;
    }

    private double[] average(double[] v) {
        double[] out = new double[v.length];
        for (int i = 0; i < v.length; i++) {
            double sum = 2 * v[i];
            for (int j : links[i]) {
                sum += v[j];
            }
            out[i] = sum / (2 + links[i].length);
        }
        return out;
    }

    /** Lowest a road may run here: on the banks just clear of the water, over a channel high enough to pass a boat. */
    private static double clearance(double px, double pz, Waterways water) {
        double out = Double.NaN;
        for (int i : water.index.near((int) Math.floor(px / 16), (int) Math.floor(pz / 16))) {
            double d = Math.hypot(water.x[i] - px, water.z[i] - pz) - water.half[i];
            if (d < 9) {
                double boat = water.half[i] > 5 ? 3.5 : 2.2;
                double need = water.level[i] + (d < 1.5 ? boat : 1.3);
                out = Double.isNaN(out) ? need : Math.max(out, need);
            }
        }
        if (water.lakeAt(px, pz) > 0.2) {
            double need = water.lakeLevelAt(px, pz) + 1.5;
            out = Double.isNaN(out) ? need : Math.max(out, need);
        }
        return out;
    }

    /**
     * Grade-limited envelope over the whole network: the lowest surface above every given height (sign 1) or the highest
     * below (sign -1). NaN heights are ignored.
     */
    private double[] envelope(ToDoubleFunction<Integer> height, int sign) {
        return envelope(height, sign, null);
    }

    /** @param walls samples whose height is settled and which pass nothing on but that; null for none */
    private double[] envelope(ToDoubleFunction<Integer> height, int sign, double[] walls) {
        double[] out = new double[x.length];
        Arrays.fill(out, sign * -1e9);
        PriorityQueue<double[]> q = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Double.compare(b[0] * sign, a[0] * sign)
                : Double.compare(a[1], b[1]));
        for (int i = 0; i < out.length; i++) {
            double h = height.applyAsDouble(i);
            if (!Double.isNaN(h)) {
                out[i] = h;
                q.add(new double[] {h, i});
            }
        }
        while (!q.isEmpty()) {
            double[] top = q.poll();
            int i = (int) top[1];
            if (top[0] != out[i]) {
                continue;
            }
            for (int j : links[i]) {
                if (walls != null && !Double.isNaN(walls[j])) {
                    continue;
                }
                double h = out[i] - sign * GRADE * Math.hypot(x[j] - x[i], z[j] - z[i]);
                if (h * sign > out[j] * sign) {
                    out[j] = h;
                    q.add(new double[] {h, j});
                }
            }
        }
        return out;
    }
}
