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
}
