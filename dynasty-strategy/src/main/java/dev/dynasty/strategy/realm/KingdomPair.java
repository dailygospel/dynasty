package dev.dynasty.strategy.realm;

import dev.dynasty.strategy.id.KingdomId;

/**
 * An unordered pair of kingdoms.
 *
 * @param a the lower id
 * @param b the higher id
 */
public record KingdomPair(KingdomId a, KingdomId b) implements Comparable<KingdomPair> {
    /** Requires {@code a < b}; use {@link #of}. */
    public KingdomPair {
        if (a.compareTo(b) >= 0) {
            throw new IllegalArgumentException("Pair must be ordered: " + a + ", " + b);
        }
    }

    /**
     * @param x one kingdom
     * @param y another
     * @return the pair in canonical order
     */
    public static KingdomPair of(KingdomId x, KingdomId y) {
        return x.compareTo(y) < 0 ? new KingdomPair(x, y) : new KingdomPair(y, x);
    }

    @Override
    public int compareTo(KingdomPair o) {
        int c = a.compareTo(o.a);
        return c != 0 ? c : b.compareTo(o.b);
    }
}
