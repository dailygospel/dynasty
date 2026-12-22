package dev.dynasty.strategy.id;

/**
 * Identifies a region within one campaign. Ids are never reused.
 *
 * @param value non-negative number
 */
public record RegionId(int value) implements Comparable<RegionId> {
    /** Validates. */
    public RegionId {
        if (value < 0) {
            throw new IllegalArgumentException("Negative region id: " + value);
        }
    }

    @Override
    public int compareTo(RegionId o) {
        return Integer.compare(value, o.value);
    }

    @Override
    public String toString() {
        return "region#" + value;
    }
}
