package dev.dynasty.strategy.war;

import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.MapGrid;
import dev.dynasty.strategy.worldgen.SettlementSite;

/** Finds ground on which two hosts can meet: open, dry and even, near where they came upon each other. */
public final class Fields {
    /** Blocks around the middle that have to be fit to fight on. */
    private static final int HALF = 88;
    private static final int SEARCH = 640;
    private static final int STEP = 32;
    /** Nobody draws up a line in somebody's street. */
    private static final int CLEAR = 230;

    private Fields() {
    }

    /**
     * @param map continent
     * @param x where the hosts met
     * @param z where the hosts met
     * @return the middle of the best field around
     */
    public static int[] find(ContinentMap map, double x, double z) {
        int cx = Math.floorDiv((int) x, MapGrid.CELL) * MapGrid.CELL;
        int cz = Math.floorDiv((int) z, MapGrid.CELL) * MapGrid.CELL;
        int[] best = {cx, cz};
        double least = Double.MAX_VALUE;
        for (int dx = -SEARCH; dx <= SEARCH; dx += STEP) {
            for (int dz = -SEARCH; dz <= SEARCH; dz += STEP) {
                double far = StrictMath.hypot(dx, dz);
                if (far > SEARCH) {
                    continue;
                }
                double way = far * 0.004;
                double cost = cost(map, cx + dx, cz + dz, least - way) + way;
                if (cost < least) {
                    least = cost;
                    best = new int[] {cx + dx, cz + dz};
                }
            }
        }
        return best;
    }

    /** @param limit cost from which on nobody cares how much worse the place is */
    private static double cost(ContinentMap map, int x, int z, double limit) {
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        double cost = 0;
        for (int dx = -HALF; dx <= HALF; dx += HALF / 4) {
            for (int dz = -HALF; dz <= HALF; dz += HALF / 4) {
                double h = map.heightAt(x + dx, z + dz);
                low = Math.min(low, h);
                high = Math.max(high, h);
                cost += switch (map.terrainAt(x + dx, z + dz)) {
                    case OCEAN, LAKE -> 9;
                    case MOUNTAIN, MARSH -> 1.2;
                    case TEMPERATE_FOREST, ENCHANTED_WOODS -> 0.35;
                    case HIGHLAND, COAST -> 0.12;
                    case BLIGHTED -> 0.08;
                    case HEARTLAND, STEPPE, TUNDRA, ARID -> 0;
                };
            }
            if (Math.max(cost, (high - low - 3) * 0.9) > limit) {
                return Double.MAX_VALUE;
            }
        }
        for (SettlementSite s : map.sites()) {
            double d = StrictMath.hypot(s.x() - x, s.z() - z);
            if (d < CLEAR + HALF) {
                cost += (CLEAR + HALF - d) * 0.2;
            }
        }
        if (cost > limit) {
            return Double.MAX_VALUE;
        }
        for (var r : map.rivers()) {
            for (var p : r.points()) {
                if (Math.abs(p.x() - x) < HALF + 8 && Math.abs(p.z() - z) < HALF + 8) {
                    cost += 1.5;
                }
            }
        }
        return cost + Math.max(0, high - low - 3) * 0.9;
    }
}
