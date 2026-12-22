package dev.dynasty.terrain;

import dev.dynasty.content.Terrain;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.MapGrid;
import dev.dynasty.strategy.worldgen.Noise;

/** The untouched lie of the land: the strategic height map plus the detail a 16-block grid cannot hold. */
final class Relief {
    private static final Terrain[] TERRAINS = Terrain.values();

    private final MapGrid grid;
    private final byte[] terrain;
    private final Spline height;
    private final Spline rugged;
    private final Noise broad;
    private final Noise fine;
    private final Noise crag;
    private final Noise shelf;
    private final Noise bendX;
    private final Noise bendZ;

    Relief(ContinentMap map) {
        grid = map.grid();
        terrain = map.grids().terrain();
        float[] h = new float[grid.count()];
        float[] r = new float[grid.count()];
        for (int i = 0; i < h.length; i++) {
            h[i] = (float) map.grids().height()[i] / ContinentMap.HEIGHT_SCALE;
            r[i] = ruggedness(TERRAINS[terrain[i]]);
        }
        height = new Spline(grid.cells(), h);
        rugged = new Spline(grid.cells(), r);
        RandomStreams streams = new RandomStreams(map.settings().seed());
        broad = new Noise(streams.stream("terrain/broad"));
        fine = new Noise(streams.stream("terrain/fine"));
        crag = new Noise(streams.stream("terrain/crag"));
        shelf = new Noise(streams.stream("terrain/shelf"));
        bendX = new Noise(streams.stream("terrain/bend_x"));
        bendZ = new Noise(streams.stream("terrain/bend_z"));
    }

    /** Height of local detail in blocks. */
    private static float ruggedness(Terrain t) {
        return switch (t) {
            case OCEAN, LAKE, COAST -> 0.6f;
            case MARSH -> 0.9f;
            case HEARTLAND -> 1.6f;
            case STEPPE -> 2.0f;
            case TUNDRA -> 2.6f;
            case TEMPERATE_FOREST -> 2.8f;
            case ARID -> 3.4f;
            case ENCHANTED_WOODS -> 4.0f;
            case BLIGHTED -> 5.0f;
            case HIGHLAND -> 7.0f;
            case MOUNTAIN -> 15.0f;
        };
    }

    /** @return smoothed strategic height, without local detail */
    double broadHeight(double x, double z) {
        return height.at(x, z);
    }

    /** @return natural surface plane before rivers, lakes, roads and settlements */
    double at(int x, int z) {
        double h = height.at(x, z);
        double amp = rugged.at(x, z);
        double above = h - Waterways.SEA;
        // Shores stay calm so the coastline is the one on the map.
        double calm = above > 0 ? Math.min(1, 0.15 + above / 9) : 0.6;
        double rolling = 0.62 * broad.fbm(x / 74.0, z / 74.0, 2) + 0.38 * fine.fbm(x / 21.0, z / 21.0, 2);
        double out = h + amp * calm * Math.min(1, 0.55 + 2 / amp) * rolling;
        if (amp > 4.5) {
            double wild = Noise.smooth(4.5, 11, amp) * calm;
            out += wild * amp * 1.25 * (crag.ridged(x / 88.0, z / 88.0, 4) - 0.52);
            out += Noise.smooth(9, 14, amp) * calm * 6.5 * (crag.ridged(x / 27.0 + 9, z / 27.0, 3) - 0.5);
            // Resistant rock layers weather into ledges and cliffs.
            double cliffs = wild * Noise.smooth(-0.15, 0.35, shelf.fbm(x / 130.0, z / 130.0, 2));
            if (cliffs > 0) {
                double step = 11;
                double q = (out + 5 * shelf.at(x / 60.0 + 40, z / 60.0)) / step;
                double f = q - Math.floor(q);
                double ledge = (Math.floor(q) + Noise.smooth(0.32, 0.68, f)) * step;
                out += cliffs * 0.8 * (ledge - q * step);
            }
        }
        return above > 0 ? Math.max(out, Waterways.SEA + Math.min(1.0, above)) : Math.min(out, Waterways.SEA - 0.5);
    }

    /** @return local ruggedness in blocks */
    double ruggedAt(double x, double z) {
        return rugged.at(x, z);
    }

    /** @return terrain at block resolution, its borders bent so they never follow the grid */
    Terrain terrainAt(int x, int z) {
        double bx = x + 13 * bendX.fbm(x / 38.0, z / 38.0, 3);
        double bz = z + 13 * bendZ.fbm(x / 38.0, z / 38.0, 3);
        return TERRAINS[terrain[grid.index(grid.toCell((int) Math.floor(bx)), grid.toCell((int) Math.floor(bz)))]];
    }

    /** @return the terrain of the nearest land, for dry ground that the coarse map calls water */
    Terrain landAt(int x, int z) {
        Terrain t = terrainAt(x, z);
        for (int r = 12; t.isWater() && r <= 48; r += 12) {
            for (int k = 0; k < 8 && t.isWater(); k++) {
                t = terrainAt(x + Integer.signum(3 - k & 3) * r * (k < 4 ? 1 : -1), z + (k % 3 - 1) * r);
            }
        }
        return t.isWater() ? Terrain.COAST : t;
    }
}
