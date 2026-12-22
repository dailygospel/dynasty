package dev.dynasty.persistence;

import com.google.gson.JsonElement;

/**
 * Upgrades one section by exactly one schema version ({@code fromVersion} to {@code fromVersion + 1}).
 *
 * <p>Every migration must have a fixture-based test (see docs/TESTING.md §3).
 */
public interface Migration {
    /** @return section id this migration applies to */
    String sectionId();

    /** @return the schema version this migration reads */
    int fromVersion();

    /**
     * @param data a deep copy of the section at {@link #fromVersion()}; may be mutated and returned
     * @return the section at {@code fromVersion() + 1}
     */
    JsonElement migrate(JsonElement data);
}
