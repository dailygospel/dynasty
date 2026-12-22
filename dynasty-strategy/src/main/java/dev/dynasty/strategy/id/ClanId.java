package dev.dynasty.strategy.id;

/**
 * Identifies a clan within one campaign. Ids are never reused.
 *
 * @param value non-negative number
 */
public record ClanId(int value) implements Comparable<ClanId> {
    /** Validates. */
    public ClanId {
        if (value < 0) {
            throw new IllegalArgumentException("Negative clan id: " + value);
        }
    }

    @Override
    public int compareTo(ClanId o) {
        return Integer.compare(value, o.value);
    }

    @Override
    public String toString() {
        return "clan#" + value;
    }
}
