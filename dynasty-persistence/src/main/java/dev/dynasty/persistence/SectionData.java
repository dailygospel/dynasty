package dev.dynasty.persistence;

import com.google.gson.JsonElement;
import java.util.Objects;

/**
 * One section of raw campaign data with its schema version.
 *
 * @param schemaVersion schema version of {@code data}, &gt;= 1
 * @param data the encoded section
 */
public record SectionData(int schemaVersion, JsonElement data) {
    /** Validates. */
    public SectionData {
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be >= 1");
        }
        Objects.requireNonNull(data, "data");
    }
}
