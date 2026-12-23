package dev.dynasty.rpg.company;

/**
 * A player's own horse.
 *
 * @param kind kind of horse, by its name in {@code steeds.json}
 * @param coat number of its coat
 * @param lame first day on which it can be ridden again; 0 if nothing ails it
 */
public record Mount(String kind, int coat, long lame) {
    /** Days a horse that was struck down needs to mend. */
    public static final int REST = 2;
    /** The packhorse everybody sets out with. Nobody sells one, and no innkeeper gives anything for it. */
    public static final String FIRST = "sumpter";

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
        return new Mount(kind, coat, today + REST);
    }
}
