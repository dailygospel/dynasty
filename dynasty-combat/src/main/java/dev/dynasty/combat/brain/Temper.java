package dev.dynasty.combat.brain;

/**
 * What kind of fighter somebody is.
 *
 * @param reaction ticks between seeing something and acting on it
 * @param defence chance to answer an attack at all, 0 to 1
 * @param timing chance that a block comes at the last moment and turns the blow
 * @param dodging chance to dash rather than block
 * @param aggression chance per tick to attack once in reach
 * @param heavy chance that an attack is a heavy one
 * @param combo most blows in a row
 */
public record Temper(int reaction, double defence, double timing, double dodging, double aggression, double heavy, int combo) {
    /**
     * @param spirit how good a day it is, 1 for one like any other
     * @return the same person on such a day
     */
    Temper on(double spirit) {
        double k = Math.pow(spirit, Brain.EAGER);
        return new Temper(reaction, Math.clamp(defence * k, 0, Math.max(defence, 0.92)), timing, dodging, Math.min(1, aggression * k), heavy, combo);
    }
}
