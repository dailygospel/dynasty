package dev.dynasty.persistence;

import com.google.gson.JsonElement;
import java.util.Optional;

/**
 * Converts a typed state object to and from JSON at the current schema version.
 *
 * @param <T> state type
 */
public interface SectionCodec<T> {
    /** @return stable section id, e.g. {@code kingdoms}; used as file name */
    String sectionId();

    /** @return current schema version written by this build */
    int currentVersion();

    /**
     * @param value state
     * @return JSON at {@link #currentVersion()}
     */
    JsonElement encode(T value);

    /**
     * @param data JSON at {@link #currentVersion()} (already migrated)
     * @return state
     * @throws IllegalArgumentException if the data is malformed
     */
    T decode(JsonElement data);

    /**
     * What a save made before this section existed is read as. A section that has always existed has no such value: its
     * absence means the save is damaged.
     *
     * @return state to start from, or empty if the section must be there
     */
    default Optional<T> whenMissing() {
        return Optional.empty();
    }
}
