package dev.dynasty.strategy.worldgen;

/** Kinds of settlement. */
public enum SettlementType {
    /** Market, workshops and walls. */
    TOWN(96, 3200, 8),
    /** Military anchor. */
    CASTLE(56, 420, 4),
    /** Farms, mines and fisheries. */
    VILLAGE(44, 560, 1);

    private final int radius;
    private final int capacity;
    private final int weight;

    SettlementType(int radius, int capacity, int weight) {
        this.radius = radius;
        this.capacity = capacity;
        this.weight = weight;
    }

    /** @return footprint radius in blocks */
    public int radius() {
        return radius;
    }

    /** @return people an average site supports */
    public int capacity() {
        return capacity;
    }

    /** @return relative political importance */
    public int weight() {
        return weight;
    }
}
