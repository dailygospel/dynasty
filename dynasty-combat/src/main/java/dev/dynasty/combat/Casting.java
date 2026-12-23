package dev.dynasty.combat;

import dev.dynasty.combat.anim.Clip;

/**
 * The gestures of a spell. As with weapons, the animation is the only source of timing: its marker {@code release} says when
 * the spell leaves the hand.
 *
 * @param id spell id
 * @param clip animation
 * @param release tick at which the spell takes effect
 * @param length tick at which the caster is ready again
 * @param pace share of the usual walking speed while casting
 */
public record Casting(String id, Clip clip, int release, int length, double pace) {
    /** Checks the order of events. */
    public Casting {
        if (!(release > 0 && release <= length)) {
            throw new IllegalArgumentException(id + ": release " + release + ", length " + length);
        }
    }

    /**
     * @param id spell id
     * @param clip animation with a {@code release} marker
     * @param pace share of the usual walking speed while casting
     * @return the casting
     */
    public static Casting of(String id, Clip clip, double pace) {
        return new Casting(id, clip, (int) Math.round(clip.marker("release") * Move.TICKS), (int) Math.round(clip.length() * Move.TICKS), pace);
    }
}
