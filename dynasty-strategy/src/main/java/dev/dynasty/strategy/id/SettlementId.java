package dev.dynasty.strategy.id;

/**
 * Identifies a settlement within one campaign. Ids are never reused.
 *
 * @param value non-negative number
 */
public record SettlementId(int value) implements Comparable<SettlementId> {
    /** Validates. */
    public SettlementId {
        if (value < 0) {
            throw new IllegalArgumentException("Negative settlement id: " + value);
        }
    }

    @Override
    public int compareTo(SettlementId o) {
        return Integer.compare(value, o.value);
    }

    @Override
    public String toString() {
        return "settlement#" + value;
    }
}
