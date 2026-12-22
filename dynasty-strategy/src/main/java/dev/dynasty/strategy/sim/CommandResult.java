package dev.dynasty.strategy.sim;

/** Outcome of a {@link StrategicCommand}. */
public sealed interface CommandResult {
    /** The command took effect. */
    record Accepted() implements CommandResult {
    }

    /**
     * Nothing changed.
     *
     * @param reason why
     */
    record Rejected(String reason) implements CommandResult {
    }

    /** @return whether the command took effect */
    default boolean accepted() {
        return this instanceof Accepted;
    }
}
