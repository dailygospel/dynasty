package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Terrain;
import java.util.Arrays;
import java.util.SplittableRandom;

/** Stage 2: temperature, rain shadow, ley lines and terrain types. */
final class ClimateStage {
    private ClimateStage() {
    }

    static void run(Draft d) {
        SplittableRandom rng = d.streams.stream("worldgen/climate");
        MapGrid g = d.grid;
        int n = g.cells();
        Noise tn = new Noise(rng);
        Noise mn = new Noise(rng);
        Noise blight = new Noise(rng);
        ley(d);
        double[] rain = rain(d);
        for (int i = 0; i < g.count(); i++) {
            double u = (double) (i % n) / n;
            double v = (double) (i / n) / n;
            double above = Math.max(0, d.height[i] - Draft.SEA);
            d.temperature[i] = Math.clamp(0.04 + 0.98 * v + 0.16 * tn.fbm(u * 5, v * 5, 4) - above * 0.0011, 0.0, 1.0);
            d.moisture[i] = 0.75 * rain[i] + 0.52 * mn.fbm(u * 5, v * 5, 5) - 0.18 * d.temperature[i];
        }
        rankTransform(d, d.moisture);
        Noise fen = new Noise(rng);
        int[] scar = blightCentres(d, rng);
        for (int i = 0; i < g.count(); i++) {
            d.terrain[i] = classify(d, i, scar, blight, fen);
        }
    }

    private static Terrain classify(Draft d, int i, int[] scars, Noise blight, Noise fen) {
        if (!d.isLand(i)) {
            return Terrain.OCEAN;
        }
        MapGrid g = d.grid;
        double h = d.height[i] - Draft.SEA;
        double t = d.temperature[i];
        double m = d.moisture[i];
        if (d.coast[i] < 2.2 && h < 14) {
            return Terrain.COAST;
        }
        for (int s : scars) {
            double wobble = 1 + 0.5 * blight.fbm(i % g.cells() / 14.0, (double) (i / g.cells()) / 14.0, 3);
            if (g.distance(i, s) < 17 * wobble) {
                return h > 95 ? Terrain.MOUNTAIN : Terrain.BLIGHTED;
            }
        }
        if (h > 92) {
            return Terrain.MOUNTAIN;
        }
        if (h > 56) {
            return Terrain.HIGHLAND;
        }
        if (t < 0.24) {
            return m > 0.80 && t > 0.12 ? Terrain.TEMPERATE_FOREST : Terrain.TUNDRA;
        }
        if (d.ley[i] > 0.62 && m > 0.38) {
            return Terrain.ENCHANTED_WOODS;
        }
        if (t > 0.62 && m < 0.36) {
            return Terrain.ARID;
        }
        if (m < 0.26) {
            return Terrain.STEPPE;
        }
        if (m > 0.55 && h < 26 && fen.fbm(i % g.cells() / 26.0, (double) (i / g.cells()) / 26.0, 3) > 0.27) {
            return Terrain.MARSH;
        }
        return m > 0.60 ? Terrain.TEMPERATE_FOREST : Terrain.HEARTLAND;
    }

    /** Marches moist westerly winds across the map; mountains wring them dry and shelter the land behind. */
    private static double[] rain(Draft d) {
        MapGrid g = d.grid;
        int n = g.cells();
        double[] out = new double[g.count()];
        for (int z = 0; z < n; z++) {
            double air = 1;
            double prev = 0;
            for (int x = 0; x < n; x++) {
                int i = g.index(x, z);
                if (!d.isLand(i)) {
                    air = Math.min(1, air + 0.03);
                    prev = 0;
                    out[i] = air;
                    continue;
                }
                double h = d.height[i] - Draft.SEA;
                double lift = Math.max(0, h - prev);
                double drop = air * (0.0022 + 0.006 * lift);
                air = Math.max(0.05, air - drop + 0.0006);
                out[i] = 0.55 * air + 9 * drop;
                prev += (h - prev) * 0.25;
            }
        }
        return blur(g, blur(g, out, 6), 6);
    }

    private static double[] blur(MapGrid g, double[] in, int r) {
        int n = g.cells();
        double[] tmp = new double[in.length];
        double[] out = new double[in.length];
        for (int pass = 0; pass < 2; pass++) {
            double[] src = pass == 0 ? in : tmp;
            double[] dst = pass == 0 ? tmp : out;
            for (int a = 0; a < n; a++) {
                double sum = 0;
                for (int b = -r; b <= r; b++) {
                    sum += src[cell(pass, a, Math.clamp(b, 0, n - 1), n)];
                }
                for (int b = 0; b < n; b++) {
                    dst[cell(pass, a, b, n)] = sum / (2 * r + 1);
                    sum += src[cell(pass, a, Math.min(n - 1, b + r + 1), n)] - src[cell(pass, a, Math.max(0, b - r), n)];
                }
            }
        }
        return out;
    }

    private static int cell(int pass, int a, int b, int n) {
        return pass == 0 ? a * n + b : b * n + a;
    }

    /** Replaces land values by their rank 0..1, so each continent has its share of wet and dry country. */
    private static void rankTransform(Draft d, double[] v) {
        int count = 0;
        for (int i = 0; i < v.length; i++) {
            if (d.isLand(i)) {
                count++;
            }
        }
        double[] sorted = new double[count];
        int k = 0;
        for (int i = 0; i < v.length; i++) {
            if (d.isLand(i)) {
                sorted[k++] = v[i];
            }
        }
        Arrays.sort(sorted);
        for (int i = 0; i < v.length; i++) {
            if (d.isLand(i)) {
                int p = Arrays.binarySearch(sorted, v[i]);
                v[i] = (double) p / Math.max(1, count - 1);
            } else {
                v[i] = 1;
            }
        }
    }

    /** Ley intensity: bright near a few long wandering lines, brightest where they cross. */
    private static void ley(Draft d) {
        SplittableRandom rng = d.streams.stream("worldgen/ley");
        MapGrid g = d.grid;
        int n = g.cells();
        int lines = 3 + rng.nextInt(2);
        Noise wander = new Noise(rng);
        Noise strength = new Noise(rng);
        for (int l = 0; l < lines; l++) {
            double angle = (l + 0.2 + 0.6 * rng.nextDouble()) * Math.PI / lines;
            double offset = (rng.nextDouble() - 0.5) * 0.5 * n;
            double phase = rng.nextDouble() * 2 * Math.PI;
            double wave = n * (0.03 + 0.05 * rng.nextDouble());
            double c = StrictMath.cos(angle);
            double s = StrictMath.sin(angle);
            for (int i = 0; i < g.count(); i++) {
                double x = i % n - n / 2.0;
                double z = (double) (i / n) - n / 2.0;
                double across = -s * x + c * z - offset;
                if (Math.abs(across) > wave + 40) {
                    continue;
                }
                double along = c * x + s * z;
                double q = (across - wave * StrictMath.sin(along * 7 / n + phase)) / 10 + 1.5 * wander.fbm(x / 40 + l * 50, z / 40, 3);
                double glow = 1 / (1 + q * q);
                d.ley[i] = d.ley[i] + (0.52 + 0.3 * strength.fbm(x / 60, z / 60, 2)) * glow;
            }
        }
        for (int i = 0; i < g.count(); i++) {
            d.ley[i] = Math.min(1, d.ley[i]);
        }
    }

    private static int[] blightCentres(Draft d, SplittableRandom rng) {
        int count = 1 + rng.nextInt(2);
        int[] out = new int[count];
        for (int k = 0; k < count; k++) {
            do {
                out[k] = rng.nextInt(d.grid.count());
            } while (!d.mainland[out[k]] || d.coast[out[k]] < 14);
        }
        return out;
    }
}
