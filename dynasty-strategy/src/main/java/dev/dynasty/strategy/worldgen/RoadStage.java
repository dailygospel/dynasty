package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.id.SettlementId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Stage 6: the road network. Candidate links come from the Gabriel graph, a minimum spanning tree joins every
 * settlement, and extra links are added wherever the tree would force a long detour. Links are pathfound over terrain
 * and prefer ground that already carries a road, so routes merge the way real ones do.
 */
final class RoadStage {
    private static final double DETOUR = 1.7;
    private static final double RIVER_CROSSING = 13;

    private RoadStage() {
    }

    static void run(Draft d) {
        int n = d.sites.size();
        int[] cell = new int[n];
        for (int i = 0; i < n; i++) {
            SettlementSite s = d.sites.get(i);
            cell[i] = d.grid.index(d.grid.toCell(s.x()), d.grid.toCell(s.z()));
        }
        List<int[]> links = gabriel(d.grid, cell);
        links.sort((a, b) -> {
            int c = Double.compare(d.grid.distance(cell[a[0]], cell[a[1]]), d.grid.distance(cell[b[0]], cell[b[1]]));
            return c != 0 ? c : a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]);
        });
        Router router = new Router(d);
        double[][] net = new double[n][n];
        for (double[] row : net) {
            Arrays.fill(row, Double.MAX_VALUE);
        }
        for (int i = 0; i < n; i++) {
            net[i][i] = 0;
        }
        List<int[]> spare = new ArrayList<>();
        for (int[] l : links) {
            if (net[l[0]][l[1]] == Double.MAX_VALUE) {
                build(d, router, cell, l, net);
            } else {
                spare.add(l);
            }
        }
        for (int[] l : spare) {
            double direct = d.grid.distance(cell[l[0]], cell[l[1]]) * MapGrid.CELL;
            boolean towns = d.sites.get(l[0]).type() == SettlementType.TOWN && d.sites.get(l[1]).type() == SettlementType.TOWN;
            if (net[l[0]][l[1]] > direct * (towns ? 1.35 : DETOUR)) {
                build(d, router, cell, l, net);
            }
        }
        for (int i = 0; i < n; i++) {
            int best = -1;
            for (int j = 0; j < n; j++) {
                if (d.sites.get(j).type() == SettlementType.TOWN && (best < 0 || net[i][j] < net[i][best])) {
                    best = j;
                }
            }
            d.sites.set(i, d.sites.get(i).withMarketTown(new SettlementId(best)));
        }
    }

    private static void build(Draft d, Router router, int[] cell, int[] l, double[][] net) {
        Road road = router.route(d.sites.get(l[0]), d.sites.get(l[1]), cell[l[0]], cell[l[1]]);
        d.roads.add(road);
        double w = road.length();
        int n = net.length;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double via = Math.min(add(net[i][l[0]], w, net[l[1]][j]), add(net[i][l[1]], w, net[l[0]][j]));
                net[i][j] = Math.min(net[i][j], via);
            }
        }
    }

    /** @return whether a road can cross the cell; rivers are bridged, lakes are not */
    static boolean passable(Draft d, int cell) {
        return d.mainland[cell] && !d.terrain[cell].isWater();
    }

    private static double add(double a, double w, double b) {
        return a == Double.MAX_VALUE || b == Double.MAX_VALUE ? Double.MAX_VALUE : a + w + b;
    }

    /** Pairs with no third settlement inside the circle they span. Always contains the Euclidean spanning tree. */
    private static List<int[]> gabriel(MapGrid g, int[] cell) {
        List<int[]> out = new ArrayList<>();
        for (int a = 0; a < cell.length; a++) {
            for (int b = a + 1; b < cell.length; b++) {
                double ab = g.distance(cell[a], cell[b]);
                boolean ok = true;
                for (int c = 0; c < cell.length && ok; c++) {
                    if (c != a && c != b) {
                        double ac = g.distance(cell[a], cell[c]);
                        double bc = g.distance(cell[b], cell[c]);
                        ok = ac * ac + bc * bc >= ab * ab;
                    }
                }
                if (ok) {
                    out.add(new int[] {a, b});
                }
            }
        }
        return out;
    }

    /** A* over the grid with reusable buffers. */
    private static final class Router {
        private final Draft d;
        private final boolean[] paved;
        /** Local obstacles too small for the grid; without them roads would run ruler-straight across plains. */
        private final double[] rough;
        private final double[] cost;
        private final int[] from;
        private final int[] stamp;
        private final CellQueue queue = new CellQueue();
        private int run;

        Router(Draft d) {
            this.d = d;
            int n = d.grid.count();
            paved = new boolean[n];
            rough = new double[n];
            Noise noise = new Noise(d.streams.stream("worldgen/roads"));
            for (int i = 0; i < n; i++) {
                double x = i % d.grid.cells();
                double z = (double) (i / d.grid.cells());
                rough[i] = 1 + 0.9 * Math.abs(noise.fbm(x / 9, z / 9, 3)) + 0.5 * Math.abs(noise.at(x / 2.7, z / 2.7));
            }
            cost = new double[n];
            from = new int[n];
            stamp = new int[n];
        }

        Road route(SettlementSite a, SettlementSite b, int start, int goal) {
            MapGrid g = d.grid;
            run++;
            queue.clear();
            stamp[start] = run;
            cost[start] = 0;
            from[start] = -1;
            queue.add(0, start);
            while (!queue.isEmpty()) {
                double key = queue.minKey();
                int i = queue.poll();
                if (i == goal) {
                    break;
                }
                if (key > cost[i] + heuristic(i, goal) + 1e-9) {
                    continue;
                }
                for (int k = 0; k < 8; k++) {
                    int j = g.neighbour(i, k);
                    if (j < 0 || !passable(d, j)) {
                        continue;
                    }
                    double c = cost[i] + step(i, j, k);
                    if (stamp[j] != run || c < cost[j]) {
                        stamp[j] = run;
                        cost[j] = c;
                        from[j] = i;
                        queue.add(c + heuristic(j, goal), j);
                    }
                }
            }
            if (stamp[goal] != run) {
                throw new IllegalStateException("No land route between " + a.id() + " and " + b.id());
            }
            return trace(a, b, goal);
        }

        private double heuristic(int i, int goal) {
            return 0.8 * d.grid.distance(i, goal);
        }

        private double step(int i, int j, int k) {
            double len = MapGrid.step(k);
            double grade = Math.abs(d.height[j] - d.height[i]) / (len * MapGrid.CELL);
            double ground = d.terrain[j] == Terrain.MARSH ? 1.7 : d.terrain[j] == Terrain.MOUNTAIN ? 1.4 : 1;
            double c = len * ground * rough[j] * (1 + 60 * grade * grade + 3 * grade);
            if (paved[j]) {
                return c * 0.5;
            }
            return c + (d.river[j] ? RIVER_CROSSING : 0);
        }

        private Road trace(SettlementSite a, SettlementSite b, int goal) {
            MapGrid g = d.grid;
            List<Road.Point> pts = new ArrayList<>();
            List<Road.Point> bridges = new ArrayList<>();
            List<Road.Point> run = new ArrayList<>();
            double length = 0;
            for (int i = goal, prev = -1; i >= 0; prev = i, i = from[i]) {
                paved[i] = true;
                Road.Point p = new Road.Point(g.toBlock(i % g.cells()), g.toBlock(i / g.cells()));
                pts.add(p);
                if (prev >= 0) {
                    length += g.distance(i, prev) * MapGrid.CELL;
                }
                if (d.river[i]) {
                    run.add(p);
                } else if (!run.isEmpty()) {
                    bridges.add(run.get(run.size() / 2));
                    run.clear();
                }
            }
            java.util.Collections.reverse(pts);
            java.util.Collections.reverse(bridges);
            boolean ta = a.type() == SettlementType.TOWN;
            boolean tb = b.type() == SettlementType.TOWN;
            boolean minor = a.type() == SettlementType.VILLAGE && b.type() == SettlementType.VILLAGE;
            Road.Kind kind = ta && tb ? Road.Kind.HIGHWAY : minor ? Road.Kind.TRACK : Road.Kind.ROAD;
            return new Road(a.id(), b.id(), kind, pts, bridges, length);
        }
    }
}
