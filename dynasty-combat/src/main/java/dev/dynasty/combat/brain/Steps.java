package dev.dynasty.combat.brain;

/**
 * How a fighter wants to move, relative to the line to its enemy.
 *
 * @param forward towards the enemy, -1 to 1
 * @param left around the enemy, -1 to 1
 * @param run whether to hurry
 */
public record Steps(double forward, double left, boolean run) {
    /** Stand still. */
    public static final Steps NONE = new Steps(0, 0, false);
}
