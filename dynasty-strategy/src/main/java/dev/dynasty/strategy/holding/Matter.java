package dev.dynasty.strategy.holding;

/**
 * Something that has happened in a holding and waits for its lord to decide.
 *
 * @param kind name in {@code matters.json}
 * @param day when it came up
 */
public record Matter(String kind, long day) {
    /** Days before somebody else decides. */
    public static final int PATIENCE = 3;
}
