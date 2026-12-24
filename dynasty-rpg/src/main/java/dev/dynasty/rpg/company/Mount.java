package dev.dynasty.rpg.company;

import dev.dynasty.combat.mounted.Breed;

/**
 * A player's own horse.
 *
 * @param kind kind of horse, by its name in {@code steeds.json}
 * @param coat number of its coat
 * @param lame first day on which it can be ridden again; 0 if nothing ails it
 * @param name what it is called; empty for horses from before they had names
 * @param breed what sets it apart from others of its kind
 */
public record Mount(String kind, int coat, long lame, String name, Breed breed) {
    /** Days a horse that was struck down needs to mend. */
    public static final int REST = 2;
    /** The packhorse everybody sets out with. Nobody sells one, and no innkeeper gives anything for it. */
    public static final String FIRST = "sumpter";

    /** Fills in what older saves do not know. */
    public Mount {
        name = name == null ? "" : name;
        breed = breed == null ? Breed.PLAIN : breed;
    }

    /**
     * A horse like any other of its kind.
     *
     * @param kind kind of horse
     * @param coat number of its coat
     * @param name what it is called
     */
    public Mount(String kind, int coat, String name) {
        this(kind, coat, 0, name, Breed.PLAIN);
    }

    /** @return whether it is only the horse they set out with, and a better one is still to be had */
    public boolean isHumble() {
        return kind.equals(FIRST);
    }

    /**
     * @param today day
     * @return whether it can be ridden
     */
    public boolean isSound(long today) {
        return today >= lame;
    }

    /**
     * It was struck down, and somebody led it away.
     *
     * @param today day
     * @return the horse, in need of rest
     */
    public Mount struck(long today) {
        return new Mount(kind, coat, today + REST, name, breed);
    }

    /**
     * @param other a horse
     * @return whether they are the same one, sound or lame
     */
    public boolean is(Mount other) {
        return kind.equals(other.kind) && coat == other.coat && name.equals(other.name) && breed.equals(other.breed);
    }
}
