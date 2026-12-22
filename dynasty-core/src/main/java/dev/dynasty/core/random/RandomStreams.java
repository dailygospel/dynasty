package dev.dynasty.core.random;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.SplittableRandom;

/**
 * Deterministic, named random streams derived from a campaign seed.
 *
 * <p>Each stream's seed depends only on the campaign seed and the stream name, so adding a new stream never
 * changes the output of existing ones. The derivation is part of the save-compatibility contract: changing it
 * changes every generated world.
 */
public final class RandomStreams {
    private final long campaignSeed;

    /**
     * Creates streams for a campaign.
     *
     * @param campaignSeed the campaign seed
     */
    public RandomStreams(long campaignSeed) {
        this.campaignSeed = campaignSeed;
    }

    /** @return the campaign seed */
    public long campaignSeed() {
        return campaignSeed;
    }

    /**
     * Returns a fresh generator for the named stream. Calling twice with the same name yields identical sequences.
     *
     * @param name stable stream name, e.g. {@code worldgen/regions}
     * @return a new generator
     */
    public SplittableRandom stream(String name) {
        return new SplittableRandom(streamSeed(name));
    }

    /**
     * Returns a fresh generator for one step of a repeating process, e.g. one day of the economy. Systems that draw
     * from {@code (name, step)} carry no generator state, so nothing random needs to be saved.
     *
     * @param name stable stream name
     * @param step step number, may be negative
     * @return a new generator
     */
    public SplittableRandom stream(String name, long step) {
        return new SplittableRandom(mix64(streamSeed(name) + mix64(step + 0x9e3779b97f4a7c15L)));
    }

    /**
     * The 64-bit seed for a named stream.
     *
     * @param name stream name
     * @return derived seed
     */
    public long streamSeed(String name) {
        Objects.requireNonNull(name, "name");
        return mix64(campaignSeed ^ mix64(fnv1a64(name)));
    }

    /** FNV-1a over UTF-8 bytes. Stable across JVMs (unlike relying on String.hashCode's 32 bits). */
    static long fnv1a64(String s) {
        long h = 0xcbf29ce484222325L;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            h ^= (b & 0xff);
            h *= 0x100000001b3L;
        }
        return h;
    }

    /** SplitMix64 finaliser. */
    static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }
}
