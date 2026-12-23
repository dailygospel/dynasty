package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Good;
import dev.dynasty.content.Terrain;
import dev.dynasty.content.TerrainProfile;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.id.RegionId;
import dev.dynasty.strategy.id.SettlementId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeMap;

/**
 * Stage 5: chooses settlement sites. Towns want water and farmland, castles want heights and borders, villages want
 * something to farm, mine or catch.
 */
final class SiteStage {
    private static final int LAND_RADIUS = 11;

    private SiteStage() {
    }

    static void run(Draft d) {
        SplittableRandom rng = d.streams.stream("worldgen/sites");
        MapGrid g = d.grid;
        int kingdoms = d.settings.kingdomCount();
        double scale = Math.clamp(d.settings.size() / 8192.0, 0.7, 1.35);
        int towns = kingdoms + (int) Math.round(kingdoms * 0.5 * scale);
        int castles = (int) Math.round(kingdoms * 1.8 * scale);
        int villages = (int) Math.round(kingdoms * 5.2 * scale);

        double[] nearWater = nearWater(d);
        double[] prominence = prominence(d);
        double[] fertility = fertility(d);
        double[] base = new double[g.count()];
        for (int i = 0; i < g.count(); i++) {
            base[i] = rng.nextDouble();
        }
        boolean[] reachable = reachable(d);
        boolean[] townGround = buildable(d, nearWater, reachable, SettlementType.TOWN);
        for (int i = 0; i < townGround.length; i++) {
            // Thousands of townsfolk cannot be fed among the peaks. Castles and mines can, so they still may stand there.
            townGround[i] &= d.terrain[i] != Terrain.MOUNTAIN;
        }
        boolean[] castleGround = buildable(d, nearWater, reachable, SettlementType.CASTLE);
        boolean[] villageGround = buildable(d, nearWater, reachable, SettlementType.VILLAGE);
        List<int[]> placed = new ArrayList<>();
        double land = 0;
        for (boolean b : d.mainland) {
            land += b ? 1 : 0;
        }
        double[] score = new double[g.count()];
        for (int i = 0; i < score.length; i++) {
            double water = Math.max(d.coast[i] < 14 ? 0.75 : 0, 1.1 * (1 - Noise.smooth(8, 16, nearWater[i])));
            score[i] = townGround[i] ? 1.5 * water + 1.6 * fertility[i] - 0.10 * d.slope(i) + 0.25 * base[i] : -1;
        }
        double spacing = Math.sqrt(land / towns);
        place(d, placed, SettlementType.TOWN, towns, score, spacing * 0.92, 0);

        for (int i = 0; i < score.length; i++) {
            score[i] = castleGround[i] ? 0.055 * prominence[i] + (borders(d, i) ? 0.55 : 0) + 0.3 * base[i] + 1 : -1;
        }
        place(d, placed, SettlementType.CASTLE, castles, score, spacing * 0.62, spacing * 0.36);

        boolean[] settled = new boolean[d.regions.size()];
        placed.forEach(p -> settled[d.region[p[0]]] = true);
        for (int i = 0; i < score.length; i++) {
            score[i] = villageGround[i] ? 0.8 * fertility[i] + 0.4 * base[i] + (settled[d.region[i]] ? 0 : 1.2) : -1;
        }
        int diggers = Math.round(villages * 0.3f);
        place(d, placed, SettlementType.VILLAGE, villages - diggers, score, 24, 20);

        // The rest go where there is something worth digging up, however poor the soil.
        double[] mineral = mineral(d);
        for (int i = 0; i < score.length; i++) {
            score[i] = villageGround[i] ? mineral[i] + 0.15 * base[i] : -1;
        }
        place(d, placed, SettlementType.VILLAGE, diggers, score, 24, 17);

        for (int k = 0; k < placed.size(); k++) {
            d.sites.add(site(d, k, placed.get(k)[0], SettlementType.values()[placed.get(k)[1]]));
        }
    }

    /** Greedy best-first placement; spacing relaxes only if the continent runs out of room. */
    private static void place(Draft d, List<int[]> placed, SettlementType type, int count, double[] score,
                              double sameSpacing, double otherSpacing) {
        Integer[] order = new Integer[score.length];
        Arrays.setAll(order, i -> i);
        Arrays.sort(order, (a, b) -> score[a] != score[b] ? Double.compare(score[b], score[a]) : Integer.compare(a, b));
        boolean[] regionUsed = new boolean[d.regions.size()];
        int found = 0;
        for (double relax = 1; found < count && relax > 0.2; relax *= 0.85) {
            for (int i : order) {
                if (found == count || score[i] < 0) {
                    break;
                }
                // First pass: at most one new village per region, so settlement spreads over the whole land.
                if (relax == 1 && type == SettlementType.VILLAGE && regionUsed[d.region[i]]) {
                    continue;
                }
                boolean ok = true;
                for (int[] p : placed) {
                    double need = (p[1] == type.ordinal() ? sameSpacing : otherSpacing) * relax;
                    if (d.grid.distance(i, p[0]) < Math.max(12, need)) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    placed.add(new int[] {i, type.ordinal()});
                    regionUsed[d.region[i]] = true;
                    found++;
                }
            }
        }
        if (found < count) {
            throw new IllegalStateException("Only placed " + found + " of " + count + " " + type + " sites");
        }
    }

    private static SettlementSite site(Draft d, int id, int cell, SettlementType type) {
        MapGrid g = d.grid;
        double[] yields = new double[d.content.goods().size()];
        double capacity = 0;
        double weight = 0;
        boolean fishing = false;
        int cx = cell % g.cells();
        int cz = cell / g.cells();
        for (int dz = -LAND_RADIUS; dz <= LAND_RADIUS; dz++) {
            for (int dx = -LAND_RADIUS; dx <= LAND_RADIUS; dx++) {
                if (dx * dx + dz * dz > LAND_RADIUS * LAND_RADIUS || !g.contains(cx + dx, cz + dz)) {
                    continue;
                }
                int i = g.index(cx + dx, cz + dz);
                fishing |= d.terrain[i].isWater() || d.river[i];
                TerrainProfile t = d.content.terrains().get(d.terrain[i]);
                if (t == null) {
                    continue;
                }
                weight++;
                capacity += t.capacity();
                for (Good good : d.content.goods()) {
                    yields[good.index()] += t.yield(good);
                }
            }
        }
        capacity /= weight;
        double[] rich = d.regions.get(d.region[cell]).richness;
        Map<DynastyId, Double> out = new TreeMap<>();
        for (Good good : d.content.goods()) {
            double y = yields[good.index()] / weight * rich[good.index()];
            if (good.id().path().equals("fish")) {
                y = fishing ? Math.max(2.4, y) : 0;
            }
            if (y > 1e-4) {
                out.put(good.id(), y);
            }
        }
        SettlementId sid = new SettlementId(id);
        return new SettlementSite(sid, type, g.toBlock(cx), g.toBlock(cz), (int) Math.round(levelled(d, cell, type)),
                new RegionId(d.region[cell]), sid, (int) (type.capacity() * (0.45 + 0.55 * capacity)), out);
    }

    /** Mean height under the footprint, kept clear of nearby water. */
    private static double levelled(Draft d, int cell, SettlementType type) {
        MapGrid g = d.grid;
        int r = type.radius() / MapGrid.CELL;
        double sum = 0;
        int count = 0;
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                int x = cell % g.cells() + dx;
                int z = cell / g.cells() + dz;
                if (dx * dx + dz * dz <= r * r && g.contains(x, z)) {
                    sum += d.height[g.index(x, z)];
                    count++;
                }
            }
        }
        return Math.max(Draft.SEA + 2, Math.max(sum / count, d.height[cell] - 6));
    }

    /** Cells whose whole footprint, plus the widest river's half width, stays dry and is not too steep to level. */
    private static boolean[] buildable(Draft d, double[] nearWater, boolean[] reachable, SettlementType type) {
        double clear = (type.radius() + 14.0) / MapGrid.CELL + 1;
        boolean[] out = new boolean[d.grid.count()];
        for (int i = 0; i < out.length; i++) {
            out[i] = reachable[i] && d.coast[i] > clear && nearWater[i] > clear && d.slope(i) < 8;
        }
        return out;
    }

    /** The largest stretch of land that can be walked without a boat. An island in a lake is no place to live: no road leads there. */
    private static boolean[] reachable(Draft d) {
        int n = d.grid.count();
        int[] shore = new int[n];
        int[] queue = new int[n];
        int best = 0;
        int most = 0;
        for (int start = 0, next = 1; start < n; start++) {
            if (shore[start] != 0 || !RoadStage.passable(d, start)) {
                continue;
            }
            int size = 0;
            queue[size++] = start;
            shore[start] = next;
            for (int head = 0; head < size; head++) {
                for (int k = 0; k < 8; k++) {
                    int j = d.grid.neighbour(queue[head], k);
                    if (j >= 0 && shore[j] == 0 && RoadStage.passable(d, j)) {
                        shore[j] = next;
                        queue[size++] = j;
                    }
                }
            }
            if (size > most) {
                most = size;
                best = next;
            }
            next++;
        }
        boolean[] out = new boolean[n];
        for (int i = 0; i < n; i++) {
            out[i] = best != 0 && shore[i] == best;
        }
        return out;
    }

    private static boolean borders(Draft d, int i) {
        for (int k = 0; k < 8; k++) {
            int x = i % d.grid.cells() + 4 * MapGrid.DX[k];
            int z = i / d.grid.cells() + 4 * MapGrid.DZ[k];
            if (d.grid.contains(x, z)) {
                int r = d.region[d.grid.index(x, z)];
                if (r >= 0 && r != d.region[i]) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Distance in cells to the nearest river or lake, up to 18. */
    private static double[] nearWater(Draft d) {
        double[] out = new double[d.grid.count()];
        Arrays.fill(out, 1e9);
        CellQueue q = new CellQueue();
        for (int i = 0; i < out.length; i++) {
            if (d.river[i] || d.terrain[i] == Terrain.LAKE) {
                out[i] = 0;
                q.add(0, i);
            }
        }
        while (!q.isEmpty()) {
            double c = q.minKey();
            int i = q.poll();
            if (c > out[i] || c > 18) {
                continue;
            }
            for (int k = 0; k < 8; k++) {
                int j = d.grid.neighbour(i, k);
                if (j >= 0 && c + MapGrid.step(k) < out[j]) {
                    out[j] = c + MapGrid.step(k);
                    q.add(out[j], j);
                }
            }
        }
        return out;
    }

    /** Height above the mean of a ring about 190 blocks out. */
    private static double[] prominence(Draft d) {
        double[] out = new double[d.grid.count()];
        for (int i = 0; i < out.length; i++) {
            if (!d.mainland[i]) {
                continue;
            }
            double sum = 0;
            int count = 0;
            for (int k = 0; k < 8; k++) {
                int x = i % d.grid.cells() + (int) (12 * MapGrid.DX[k] / MapGrid.step(k));
                int z = i / d.grid.cells() + (int) (12 * MapGrid.DZ[k] / MapGrid.step(k));
                if (d.grid.contains(x, z)) {
                    sum += Math.max(Draft.SEA, d.height[d.grid.index(x, z)]);
                    count++;
                }
            }
            out[i] = Math.clamp(d.height[i] - sum / Math.max(1, count), -20.0, 30.0);
        }
        return out;
    }

    /** Value of ores, salt and ley crystal within reach, relative to the richest spot on the continent. */
    private static double[] mineral(Draft d) {
        List<Good> dug = d.content.goods().stream()
                .filter(g -> List.of("iron_ore", "silver_ore", "stone", "salt", "ley_crystal").contains(g.id().path())).toList();
        double[] own = new double[d.grid.count()];
        for (int i = 0; i < own.length; i++) {
            TerrainProfile t = d.content.terrains().get(d.terrain[i]);
            if (t != null && d.mainland[i]) {
                for (Good g : dug) {
                    own[i] = Math.max(own[i], t.yield(g) * g.basePrice() * d.regions.get(d.region[i]).richness[g.index()]);
                }
            }
        }
        double[] out = new double[own.length];
        double max = 0;
        for (int i = 0; i < own.length; i++) {
            double sum = own[i];
            for (int r = 4; r <= 8; r += 4) {
                for (int k = 0; k < 8; k++) {
                    int x = i % d.grid.cells() + r * MapGrid.DX[k];
                    int z = i / d.grid.cells() + r * MapGrid.DZ[k];
                    sum += d.grid.contains(x, z) ? own[d.grid.index(x, z)] : 0;
                }
            }
            out[i] = sum;
            max = Math.max(max, sum);
        }
        for (int i = 0; i < out.length; i++) {
            out[i] /= max;
        }
        return out;
    }

    /** Terrain capacity, softened by the neighbourhood so a lone good cell does not attract a town. */
    private static double[] fertility(Draft d) {
        double[] own = new double[d.grid.count()];
        for (int i = 0; i < own.length; i++) {
            TerrainProfile t = d.terrain[i] == Terrain.LAKE ? null : d.content.terrains().get(d.terrain[i]);
            own[i] = t == null ? 0.3 : t.capacity();
        }
        double[] out = new double[own.length];
        for (int i = 0; i < own.length; i++) {
            double sum = own[i];
            for (int k = 0; k < 8; k++) {
                int x = i % d.grid.cells() + 5 * MapGrid.DX[k];
                int z = i / d.grid.cells() + 5 * MapGrid.DZ[k];
                sum += d.grid.contains(x, z) ? own[d.grid.index(x, z)] : 0;
            }
            out[i] = sum / 9;
        }
        return out;
    }
}
