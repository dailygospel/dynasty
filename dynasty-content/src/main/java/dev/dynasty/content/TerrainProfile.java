package dev.dynasty.content;

import java.util.List;

/**
 * What a terrain type offers settlers.
 *
 * @param terrain terrain type
 * @param capacity relative number of people the land supports; 1 is average
 * @param yields units per worker-day, indexed by {@link Good#index()}
 */
public record TerrainProfile(Terrain terrain, double capacity, List<Double> yields) {
    /** Defensive copy. */
    public TerrainProfile {
        yields = List.copyOf(yields);
    }

    /**
     * @param good good
     * @return units per worker-day
     */
    public double yield(Good good) {
        return yields.get(good.index());
    }
}
