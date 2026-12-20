package dev.dynasty.persistence;

import java.util.List;
import java.util.Map;

/**
 * Result of loading the newest valid generation.
 *
 * @param generation generation number that was loaded
 * @param gameVersion DYNASTY version string recorded at save time
 * @param sections raw sections as stored (not yet migrated)
 * @param problems problems with newer generations that were skipped; empty on a clean load
 */
public record LoadResult(long generation, String gameVersion, Map<String, SectionData> sections, List<String> problems) {
    /** Defensive copies. */
    public LoadResult {
        sections = Map.copyOf(sections);
        problems = List.copyOf(problems);
    }

    /** @return whether a fallback to an older generation happened */
    public boolean recovered() {
        return !problems.isEmpty();
    }
}
