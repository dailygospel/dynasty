package dev.dynasty.strategy.holding;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Everything that changes a holding for better or worse, added up.
 *
 * @param values how much, by kind; what is missing is 0
 */
public record Boons(Map<Boon, Double> values) {
    /** Nothing at all. */
    public static final Boons NONE = new Boons(Map.of());

    /** Sorted defensive copy. */
    public Boons {
        EnumMap<Boon, Double> m = new EnumMap<>(Boon.class);
        m.putAll(values);
        values = Collections.unmodifiableMap(m);
    }

    /**
     * @param b kind
     * @return how much of it
     */
    public double get(Boon b) {
        return values.getOrDefault(b, 0.0);
    }

    /**
     * @param o more of them
     * @param times how often
     * @return the sum
     */
    public Boons plus(Boons o, double times) {
        if (times == 0 || o.values.isEmpty()) {
            return this;
        }
        EnumMap<Boon, Double> m = new EnumMap<>(Boon.class);
        m.putAll(values);
        o.values.forEach((k, v) -> m.merge(k, v * times, Double::sum));
        return new Boons(m);
    }
}
