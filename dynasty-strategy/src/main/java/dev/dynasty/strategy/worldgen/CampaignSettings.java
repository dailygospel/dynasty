package dev.dynasty.strategy.worldgen;

import java.util.Objects;

/**
 * Everything the player chooses that shapes a new campaign. Same settings, same world.
 *
 * @param seed campaign seed
 * @param size continent edge length in blocks, a multiple of 1024 from {@value #MIN_SIZE} to {@value #MAX_SIZE}
 * @param kingdomCount kingdoms at the dawn of history; wars and secessions can shift the final count by one
 * @param historyYears years simulated before the campaign begins
 * @param difficulty difficulty
 */
public record CampaignSettings(long seed, int size, int kingdomCount, int historyYears, Difficulty difficulty) {
    /** Smallest continent. */
    public static final int MIN_SIZE = 4096;
    /** Largest continent. */
    public static final int MAX_SIZE = 16384;
    /** What a player gets who changes nothing: far enough between towns to be glad of a horse. */
    public static final int DEFAULT_SIZE = 12288;

    /** Validates ranges. */
    public CampaignSettings {
        Objects.requireNonNull(difficulty);
        if (size < MIN_SIZE || size > MAX_SIZE || size % 1024 != 0) {
            throw new IllegalArgumentException("size must be a multiple of 1024 in " + MIN_SIZE + ".." + MAX_SIZE);
        }
        if (kingdomCount < 3 || kingdomCount > 8) {
            throw new IllegalArgumentException("kingdomCount must be 3..8");
        }
        if (historyYears < 0 || historyYears > 200) {
            throw new IllegalArgumentException("historyYears must be 0..200");
        }
    }

    /**
     * @param seed campaign seed
     * @return the default campaign: {@value #DEFAULT_SIZE} blocks, 6 kingdoms, 100 years of history
     */
    public static CampaignSettings standard(long seed) {
        return new CampaignSettings(seed, DEFAULT_SIZE, 6, 100, Difficulty.STANDARD);
    }
}
