package dev.dynasty.terrain;

import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.worldgen.Road;
import java.util.Optional;

/**
 * The finished surface of one chunk. Columns are indexed {@code z * 16 + x}. Heights are surface planes: 70 means the
 * top block is y=69.
 */
public final class LandChunk {
    /** Water value of dry columns. */
    public static final int DRY = Integer.MIN_VALUE;

    final int[] ground = new int[256];
    final int[] water = new int[256];
    final int[] deck = new int[256];
    final byte[] cover = new byte[256];
    final byte[] terrain = new byte[256];
    final byte[] paving = new byte[256];
    final byte[] slope = new byte[256];
    final boolean[] step = new boolean[256];
    final boolean[] pier = new boolean[256];
    final boolean[] river = new boolean[256];
    final Road.Kind[] way = new Road.Kind[256];
    private static final Terrain[] TERRAINS = Terrain.values();
    private static final Paving[] PAVINGS = Paving.values();

    /** What the streets of a settlement are laid with, named after the stone of its {@link Look}. */
    public enum Paving {
        /** Whatever lies about, as on every road. */
        GREY,
        /** Brick and cobbles. */
        BRICK,
        /** Greenish river stone. */
        TUFF,
        /** Slate. */
        DARK,
        /** Chalk and limestone. */
        PALE,
        /** Sandstone. */
        SAND,
        /** Trodden clay and sun-baked brick. */
        MUD
    }

    /**
     * @param i column
     * @return ground surface plane; the river bed under water
     */
    public int ground(int i) {
        return ground[i];
    }

    /**
     * @param i column
     * @return water surface plane, or {@link #DRY}
     */
    public int water(int i) {
        return water[i];
    }

    /**
     * @param i column
     * @return surface plane of the bridge deck; only meaningful under {@link Ground#BRIDGE} and {@link Ground#PARAPET}
     */
    public int deck(int i) {
        return deck[i];
    }

    /**
     * @param i column
     * @return what covers the ground
     */
    public Ground cover(int i) {
        return Ground.of(cover[i]);
    }

    /**
     * @param i column
     * @return terrain type
     */
    public Terrain terrain(int i) {
        return TERRAINS[terrain[i]];
    }

    /**
     * @param i column
     * @return what streets are laid with here
     */
    public Paving paving(int i) {
        return PAVINGS[paving[i]];
    }

    /**
     * @param i column
     * @return height difference to the steepest neighbour in blocks
     */
    public int slope(int i) {
        return slope[i];
    }

    /**
     * @param i column
     * @return whether a half step lies on the road here, easing the climb to the next block
     */
    public boolean step(int i) {
        return step[i];
    }

    /**
     * @param i column
     * @return whether a bridge pier stands here
     */
    public boolean pier(int i) {
        return pier[i];
    }

    /**
     * @param i column
     * @return whether the water belongs to a river
     */
    public boolean river(int i) {
        return river[i];
    }

    /**
     * @param i column
     * @return the kind of road that crosses here, on the ground or on a bridge
     */
    public Optional<Road.Kind> way(int i) {
        return Optional.ofNullable(way[i]);
    }

    /**
     * @param i column
     * @return surface plane someone walking here stands on: the deck on bridges, otherwise the ground
     */
    public int walk(int i) {
        Ground g = cover(i);
        return g == Ground.BRIDGE ? deck[i] : ground[i];
    }
}
