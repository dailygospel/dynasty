package dev.dynasty.strategy.id;

/**
 * Identifies a kingdom within one campaign. Ids are never reused.
 *
 * @param value non-negative number
 */
public record KingdomId(int value) implements Comparable<KingdomId> {
    /** Validates. */
    public KingdomId {
        if (value < 0) {
            throw new IllegalArgumentException("Negative kingdom id: " + value);
        }
    }

    @Override
    public int compareTo(KingdomId o) {
        return Integer.compare(value, o.value);
    }

    @Override
    public String toString() {
        return "kingdom#" + value;
    }
}
