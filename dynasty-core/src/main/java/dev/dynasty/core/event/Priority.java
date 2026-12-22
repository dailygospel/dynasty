package dev.dynasty.core.event;

/** Handler ordering. Handlers run in declaration order of this enum. */
public enum Priority {
    /** Runs first; may cancel. */
    EARLY,
    /** Default; may cancel. */
    NORMAL,
    /** Runs after normal handlers; may not cancel. */
    LATE,
    /** Observes the final outcome; may not cancel or mutate game state. */
    MONITOR;

    boolean mayCancel() {
        return this == EARLY || this == NORMAL;
    }
}
