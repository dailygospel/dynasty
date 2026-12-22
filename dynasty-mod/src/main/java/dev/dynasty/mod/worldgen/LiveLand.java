package dev.dynasty.mod.worldgen;

import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.LandModel;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * The land model of the running campaign. Minecraft creates generators from data, long before a campaign is loaded, so
 * they look the model up here. Bound before the first level is created, cleared when the server stops.
 */
public final class LiveLand {
    private static final int SLOTS = 4096;
    private static volatile Bound bound;

    private record Slot(int x, int z, LandChunk chunk) {
    }

    /** Model with a small lock-free cache: biomes, terrain and every plant ask for the same chunks. */
    private record Bound(LandModel model, AtomicReferenceArray<Slot> cache) {
    }

    private LiveLand() {
    }

    /**
     * Makes a model current.
     *
     * @param model land of the campaign being started
     */
    public static void bind(LandModel model) {
        bound = new Bound(model, new AtomicReferenceArray<>(SLOTS));
    }

    /** Forgets the current model. */
    public static void clear() {
        bound = null;
    }

    /** @return whether a campaign is bound */
    public static boolean isBound() {
        return bound != null;
    }

    /** @return the current model */
    public static LandModel model() {
        return current().model;
    }

    /**
     * @param chunkX chunk x
     * @param chunkZ chunk z
     * @return the surface of a chunk
     */
    public static LandChunk chunk(int chunkX, int chunkZ) {
        Bound b = current();
        int i = (chunkX & 63) << 6 | chunkZ & 63;
        Slot s = b.cache.get(i);
        if (s == null || s.x != chunkX || s.z != chunkZ) {
            s = new Slot(chunkX, chunkZ, b.model.chunk(chunkX, chunkZ));
            b.cache.set(i, s);
        }
        return s.chunk;
    }

    /**
     * @param x block x
     * @param z block z
     * @return index of a column inside its chunk
     */
    public static int column(int x, int z) {
        return (z & 15) << 4 | x & 15;
    }

    private static Bound current() {
        Bound b = bound;
        if (b == null) {
            throw new IllegalStateException("No campaign is loaded, so there is no land to generate");
        }
        return b;
    }
}
