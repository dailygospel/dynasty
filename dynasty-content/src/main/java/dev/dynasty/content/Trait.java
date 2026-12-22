package dev.dynasty.content;

/** Personality traits of lords. Drives history now and strategic AI later. */
public enum Trait {
    /** Keeps their word. */
    HONOURABLE,
    /** Rules by fear. */
    CRUEL,
    /** Wants more. */
    AMBITIOUS,
    /** Avoids risk. */
    CAUTIOUS,
    /** Gives freely. */
    GENEROUS,
    /** Hoards wealth. */
    GREEDY,
    /** Devoted to learning. */
    SCHOLARLY,
    /** Quick to anger. */
    WRATHFUL,
    /** Plays the long game. */
    PATIENT;

    /**
     * @param other another trait
     * @return whether one person cannot hold both
     */
    public boolean conflictsWith(Trait other) {
        return this == other || pair(other, GENEROUS, GREEDY) || pair(other, HONOURABLE, CRUEL)
                || pair(other, AMBITIOUS, CAUTIOUS) || pair(other, WRATHFUL, PATIENT);
    }

    private boolean pair(Trait other, Trait a, Trait b) {
        return this == a && other == b || this == b && other == a;
    }
}
