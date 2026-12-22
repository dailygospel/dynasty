package dev.dynasty.persistence;

import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Ordered, gap-free migration chains per section. */
public final class MigrationRegistry {
    private final Map<String, Map<Integer, Migration>> bySection = new HashMap<>();

    /**
     * Registers a migration.
     *
     * @param m migration
     * @return this
     * @throws IllegalArgumentException if a migration from the same version is already registered
     */
    public MigrationRegistry register(Migration m) {
        Objects.requireNonNull(m);
        if (m.fromVersion() < 1) {
            throw new IllegalArgumentException("fromVersion must be >= 1");
        }
        Migration prev = bySection.computeIfAbsent(m.sectionId(), k -> new HashMap<>()).putIfAbsent(m.fromVersion(), m);
        if (prev != null) {
            throw new IllegalArgumentException("Duplicate migration for " + m.sectionId() + " v" + m.fromVersion());
        }
        return this;
    }

    /**
     * Migrates section data up to {@code targetVersion}.
     *
     * @param sectionId section
     * @param in data on disk
     * @param targetVersion version the codec reads
     * @return migrated data
     * @throws NewerSaveException if {@code in} is newer than {@code targetVersion}
     * @throws PersistenceException if a step in the chain is missing
     */
    public SectionData migrate(String sectionId, SectionData in, int targetVersion) throws PersistenceException {
        if (in.schemaVersion() > targetVersion) {
            throw new NewerSaveException(sectionId, in.schemaVersion(), targetVersion);
        }
        Map<Integer, Migration> chain = bySection.getOrDefault(sectionId, Map.of());
        JsonElement data = in.data().deepCopy();
        for (int v = in.schemaVersion(); v < targetVersion; v++) {
            Migration m = chain.get(v);
            if (m == null) {
                throw new PersistenceException("Missing migration for section '" + sectionId + "' v" + v + " -> v" + (v + 1));
            }
            data = Objects.requireNonNull(m.migrate(data), "migration returned null");
        }
        return new SectionData(targetVersion, data);
    }
}
