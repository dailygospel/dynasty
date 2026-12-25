package dev.dynasty.strategy.war;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dynasty.content.TroopKind;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * What soldiers are worth to a host, as measured in battles fought soldier by soldier: see {@code strengths.json}, which
 * the harness writes.
 */
public final class Strengths {
    private final Map<String, Map<TroopKind, Double>> worth;
    private final double steepness;
    private final double growth;
    private final double lead;
    private final double arrows;
    private final double hooves;

    /**
     * @param worth what one soldier is worth, by culture and kind; a footman of the first culture is 1
     * @param steepness how surely the stronger side wins
     * @param growth how much more surely it does in a bigger battle
     * @param lead what a point of skill adds
     * @param arrows what archers gain from having others stand before them
     * @param hooves what riders gain from the enemy's archers, and lose to those on foot
     */
    public Strengths(Map<String, Map<TroopKind, Double>> worth, double steepness, double growth, double lead, double arrows, double hooves) {
        this.worth = worth;
        this.steepness = steepness;
        this.growth = growth;
        this.lead = lead;
        this.arrows = arrows;
        this.hooves = hooves;
    }

    /**
     * Reads what ships with DYNASTY.
     *
     * @return the strengths
     */
    public static Strengths loadBundled() {
        try (InputStream in = Strengths.class.getResourceAsStream("/data/dynasty/strategy/strengths.json")) {
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return read(o);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * @param o content of {@code strengths.json}
     * @return the strengths
     */
    public static Strengths read(JsonObject o) {
        Map<String, Map<TroopKind, Double>> worth = new TreeMap<>();
        o.getAsJsonObject("worth").entrySet().forEach(c -> {
            Map<TroopKind, Double> m = new EnumMap<>(TroopKind.class);
            for (TroopKind k : TroopKind.values()) {
                m.put(k, c.getValue().getAsJsonObject().get(k.key()).getAsDouble());
            }
            worth.put(c.getKey(), m);
        });
        return new Strengths(worth, o.get("steepness").getAsDouble(), o.get("growth").getAsDouble(), o.get("lead").getAsDouble(),
                o.get("arrows").getAsDouble(), o.get("hooves").getAsDouble());
    }

    /**
     * @param s one side
     * @param against the other
     * @return what it is worth in this battle
     */
    public double strength(Resolver.Side s, Resolver.Side against) {
        Map<TroopKind, Double> w = worth.get(s.culture().path());
        double foot = 0;
        double bows = 0;
        double horse = 0;
        int all = 0;
        for (Map.Entry<TroopKind, Integer> e : s.troops().men().entrySet()) {
            double v = w.get(e.getKey()) * e.getValue();
            all += e.getValue();
            if (e.getKey().rides()) {
                horse += v;
            } else if (e.getKey().shoots()) {
                bows += v;
            } else {
                foot += v;
            }
        }
        double exposed = share(against, true);
        double screened = foot + bows > 0 ? foot / (foot + bows) : 0;
        double sum = foot + bows * (1 + arrows * screened) + horse * (1 + hooves * (exposed - 0.25));
        return all == 0 ? 0 : sum * (1 + lead * s.skill());
    }

    private static double share(Resolver.Side s, boolean bows) {
        int n = 0;
        for (Map.Entry<TroopKind, Integer> e : s.troops().men().entrySet()) {
            n += e.getKey().shoots() == bows && !e.getKey().rides() ? e.getValue() : 0;
        }
        return n / (double) Math.max(1, s.troops().size());
    }

    /**
     * @param a one side
     * @param b the other
     * @return the logarithm of the odds on the first side
     */
    public double edge(Resolver.Side a, Resolver.Side b) {
        return edge(a, b, 1);
    }

    /**
     * @param a one side
     * @param b the other
     * @param cover how many times what it is the second side is made by what it stands behind
     * @return the logarithm of the odds on the first side
     */
    public double edge(Resolver.Side a, Resolver.Side b, double cover) {
        double x = strength(a, b);
        double y = strength(b, a) * cover;
        if (x <= 0 || y <= 0) {
            return x > y ? 50 : -50;
        }
        double size = StrictMath.sqrt(Math.min(150, a.troops().size() + b.troops().size()) / 60.0);
        return steepness * StrictMath.pow(size, growth) * StrictMath.log(x / y);
    }
}
