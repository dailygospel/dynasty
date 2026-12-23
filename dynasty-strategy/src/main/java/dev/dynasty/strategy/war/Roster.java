package dev.dynasty.strategy.war;

import dev.dynasty.content.TroopKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * So many soldiers of each kind.
 *
 * @param men number by kind; kinds nobody belongs to are left out
 */
public record Roster(Map<TroopKind, Integer> men) {
    /** Nobody. */
    public static final Roster NONE = new Roster(Map.of());

    /** Defensive copy in the order of the kinds. */
    public Roster {
        EnumMap<TroopKind, Integer> m = new EnumMap<>(TroopKind.class);
        men.forEach((k, n) -> {
            if (n < 0) {
                throw new IllegalArgumentException(n + " of " + k);
            }
            if (n > 0) {
                m.put(k, n);
            }
        });
        men = Collections.unmodifiableMap(m);
    }

    /**
     * Shares out a number of people by weight. Nobody is lost to rounding.
     *
     * @param weights share of each kind
     * @param count people
     * @return the roster
     */
    public static Roster share(Map<TroopKind, Double> weights, int count) {
        double sum = 0;
        for (TroopKind k : TroopKind.values()) {
            sum += weights.getOrDefault(k, 0.0);
        }
        EnumMap<TroopKind, Integer> out = new EnumMap<>(TroopKind.class);
        if (sum <= 0 || count <= 0) {
            return NONE;
        }
        List<TroopKind> kinds = new ArrayList<>();
        Map<TroopKind, Double> rest = new EnumMap<>(TroopKind.class);
        int given = 0;
        for (TroopKind k : TroopKind.values()) {
            double exact = weights.getOrDefault(k, 0.0) / sum * count;
            int n = (int) exact;
            out.put(k, n);
            given += n;
            rest.put(k, exact - n);
            kinds.add(k);
        }
        kinds.sort(Comparator.comparing((TroopKind k) -> rest.get(k)).reversed().thenComparing(Comparator.naturalOrder()));
        for (int i = 0; given < count; i++, given++) {
            out.merge(kinds.get(i % kinds.size()), 1, Integer::sum);
        }
        return new Roster(out);
    }

    /**
     * @param kind kind
     * @return how many there are
     */
    public int of(TroopKind kind) {
        return men.getOrDefault(kind, 0);
    }

    /** @return everybody */
    public int size() {
        return men.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * @param other more people
     * @return both together
     */
    public Roster plus(Roster other) {
        EnumMap<TroopKind, Integer> m = new EnumMap<>(TroopKind.class);
        m.putAll(men);
        other.men.forEach((k, n) -> m.merge(k, n, Integer::sum));
        return new Roster(m);
    }

    /**
     * @param other people who leave; of a kind there is less of, only as many as there are
     * @return the rest
     */
    public Roster minus(Roster other) {
        EnumMap<TroopKind, Integer> m = new EnumMap<>(TroopKind.class);
        men.forEach((k, n) -> m.put(k, Math.max(0, n - other.of(k))));
        return new Roster(m);
    }

    /**
     * @param count people
     * @return so many of them, of each kind in proportion
     */
    public Roster part(int count) {
        EnumMap<TroopKind, Double> w = new EnumMap<>(TroopKind.class);
        men.forEach((k, n) -> w.put(k, (double) n));
        Roster r = share(w, Math.min(count, size()));
        return r.minus(r.minus(this));
    }
}
