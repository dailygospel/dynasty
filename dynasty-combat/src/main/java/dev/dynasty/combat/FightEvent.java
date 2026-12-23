package dev.dynasty.combat;

/** Something a fighter just did, for whoever shows it to the players. */
public sealed interface FightEvent {
    /**
     * A new action began, and with it a new animation.
     *
     * @param act what
     */
    record Began(Act act) implements FightEvent {
    }

    /**
     * A heavy attack is wound up: the moment to flash a warning.
     *
     * @param move the attack
     */
    record WoundUp(Move move) implements FightEvent {
    }

    /**
     * The blade starts to cut.
     *
     * @param move the attack
     */
    record Swung(Move move) implements FightEvent {
    }

    /**
     * An arrow leaves the string.
     *
     * @param power 0 to 1
     * @param spread degrees it may stray
     */
    record Loosed(double power, double spread) implements FightEvent {
    }

    /**
     * A spell leaves the hand.
     *
     * @param casting which
     */
    record Cast(Casting casting) implements FightEvent {
    }

    /** Out of breath. */
    record Exhausted() implements FightEvent {
    }
}
