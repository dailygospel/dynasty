package dev.dynasty.simharness;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.dynasty.content.TroopKind;
import dev.dynasty.strategy.war.Resolver;
import dev.dynasty.strategy.war.Strengths;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/** Finds out what soldiers must be worth for the resolver to say what happened in battles that were really fought. */
final class Fitting {
    private static final List<String> PEOPLES = List.of("ostrane", "vaelmark", "sarith", "druhmar", "celestine", "grael");
    private static final int KINDS = TroopKind.values().length;
    private static final int WORTH = PEOPLES.size() * KINDS;
    /** Besides what everybody is worth: steepness, growth, lead, arrows, hooves. */
    private static final int MORE = 5;
    private static final int STEPS = 900;
    /** How much it takes to believe that a people differs from the others. */
    private static final double DOUBT = 0.35;

    private final List<BattleHarness.Fought> battles;

    Fitting(List<BattleHarness.Fought> battles) {
        this.battles = battles;
    }

    private static Strengths strengths(double[] p) {
        Map<String, Map<TroopKind, Double>> worth = new TreeMap<>();
        for (int c = 0; c < PEOPLES.size(); c++) {
            Map<TroopKind, Double> m = new EnumMap<>(TroopKind.class);
            for (TroopKind k : TroopKind.values()) {
                m.put(k, Math.exp(p[c * KINDS + k.ordinal()]));
            }
            worth.put(PEOPLES.get(c), m);
        }
        return new Strengths(worth, p[WORTH], p[WORTH + 1], p[WORTH + 2], p[WORTH + 3], p[WORTH + 4]);
    }

    /** How surprising the battles are if everybody is worth that much. */
    private double cost(double[] p) {
        Resolver r = new Resolver(strengths(p));
        double sum = 0;
        for (BattleHarness.Fought f : battles) {
            double q = Math.clamp(r.odds(f.a(), f.b()), 1e-4, 1 - 1e-4);
            double w = f.outcome().won();
            sum -= f.outcome().fights() * (w * Math.log(q) + (1 - w) * Math.log(1 - q));
        }
        for (int k = 0; k < KINDS; k++) {
            double mean = 0;
            for (int c = 0; c < PEOPLES.size(); c++) {
                mean += p[c * KINDS + k] / PEOPLES.size();
            }
            for (int c = 0; c < PEOPLES.size(); c++) {
                double d = (p[c * KINDS + k] - mean) / DOUBT;
                sum += d * d / 2;
            }
        }
        // A footman of the first people is the measure of all others.
        double one = p[TroopKind.FOOTMAN.ordinal()];
        return sum + one * one * 1000;
    }

    /** @return the content of {@code strengths.json} */
    String solve() {
        double[] p = new double[WORTH + MORE];
        double[] first = {0.45, 1, 2.4, 0.8, 1.2, 1.8, 3.2};
        for (int i = 0; i < WORTH; i++) {
            p[i] = Math.log(first[i % KINDS]);
        }
        System.arraycopy(new double[] {5, 0.5, 0.01, 0.2, 0.5}, 0, p, WORTH, MORE);
        double[] m = new double[p.length];
        double[] v = new double[p.length];
        for (int step = 1; step <= STEPS; step++) {
            double[] now = p.clone();
            double[] g = IntStream.range(0, p.length).parallel().mapToDouble(i -> {
                double h = 1e-4;
                double[] up = now.clone();
                double[] down = now.clone();
                up[i] += h;
                down[i] -= h;
                return (cost(up) - cost(down)) / (2 * h);
            }).toArray();
            double rate = 0.03 * (1 - step / (STEPS + 1.0));
            for (int i = 0; i < p.length; i++) {
                m[i] = 0.9 * m[i] + 0.1 * g[i];
                v[i] = 0.99 * v[i] + 0.01 * g[i] * g[i];
                p[i] -= rate * (i == WORTH ? 3 : 1) * (m[i] / (1 - Math.pow(0.9, step))) / (Math.sqrt(v[i] / (1 - Math.pow(0.99, step))) + 1e-9);
            }
            if (step % 100 == 0) {
                System.out.printf("%d: %.1f%n", step, cost(p) / battles.size());
            }
        }
        return json(p);
    }

    private static String json(double[] p) {
        JsonObject worth = new JsonObject();
        for (int c = 0; c < PEOPLES.size(); c++) {
            JsonObject o = new JsonObject();
            for (TroopKind k : TroopKind.values()) {
                o.addProperty(k.key(), round(Math.exp(p[c * KINDS + k.ordinal()])));
            }
            worth.add(PEOPLES.get(c), o);
        }
        JsonObject out = new JsonObject();
        out.add("worth", worth);
        String[] names = {"steepness", "growth", "lead", "arrows", "hooves"};
        for (int i = 0; i < MORE; i++) {
            out.addProperty(names[i], round(p[WORTH + i]));
        }
        return new GsonBuilder().setPrettyPrinting().create().toJson(out) + "\n";
    }

    private static double round(double d) {
        return Math.round(d * 1000) / 1000.0;
    }
}
