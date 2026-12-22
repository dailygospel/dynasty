package dev.dynasty.strategy.id;

/**
 * Identifies a lord within one campaign. Ids are never reused.
 *
 * @param value non-negative number
 */
public record LordId(int value) implements Comparable<LordId> {
    /** Validates. */
    public LordId {
        if (value < 0) {
            throw new IllegalArgumentException("Negative lord id: " + value);
        }
    }

    @Override
    public int compareTo(LordId o) {
        return Integer.compare(value, o.value);
    }

    @Override
    public String toString() {
        return "lord#" + value;
    }
}
