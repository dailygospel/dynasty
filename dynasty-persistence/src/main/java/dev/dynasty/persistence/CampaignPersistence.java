package dev.dynasty.persistence;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Typed facade over {@link CampaignStore}: encodes registered sections, and on load migrates and decodes them.
 */
public final class CampaignPersistence {
    private final CampaignStore store;
    private final MigrationRegistry migrations;
    private final Map<String, SectionCodec<?>> codecs = new LinkedHashMap<>();
    private final String gameVersion;

    /**
     * @param store backing store
     * @param migrations migration chains
     * @param gameVersion DYNASTY version string recorded in each save
     */
    public CampaignPersistence(CampaignStore store, MigrationRegistry migrations, String gameVersion) {
        this.store = Objects.requireNonNull(store);
        this.migrations = Objects.requireNonNull(migrations);
        this.gameVersion = Objects.requireNonNull(gameVersion);
    }

    /**
     * Registers a section codec.
     *
     * @param codec codec
     * @return this
     */
    public CampaignPersistence register(SectionCodec<?> codec) {
        if (codecs.putIfAbsent(codec.sectionId(), codec) != null) {
            throw new IllegalArgumentException("Duplicate section: " + codec.sectionId());
        }
        return this;
    }

    /**
     * Saves a consistent snapshot. Every registered section must be present.
     *
     * @param snapshot section id to state object, all taken at the same tick boundary
     * @return generation number
     * @throws IOException on IO failure
     */
    public long save(Map<String, ?> snapshot) throws IOException {
        if (!snapshot.keySet().equals(codecs.keySet())) {
            throw new IllegalArgumentException("Snapshot sections " + snapshot.keySet() + " != registered " + codecs.keySet());
        }
        Map<String, SectionData> raw = new HashMap<>();
        for (SectionCodec<?> c : codecs.values()) {
            raw.put(c.sectionId(), new SectionData(c.currentVersion(), encode(c, snapshot.get(c.sectionId()))));
        }
        return store.save(gameVersion, raw);
    }

    /**
     * Loads, migrates and decodes all registered sections.
     *
     * @return decoded campaign
     * @throws PersistenceException if no valid save exists, a section that must be there is missing, newer, or un-migratable
     * @throws IOException if the store cannot be read
     */
    public LoadedCampaign load() throws PersistenceException, IOException {
        LoadResult r = store.load();
        Map<String, Object> out = new LinkedHashMap<>();
        for (SectionCodec<?> c : codecs.values()) {
            SectionData d = r.sections().get(c.sectionId());
            if (d == null) {
                Object fresh = c.whenMissing().orElse(null);
                if (fresh == null) {
                    throw new PersistenceException("Save is missing section '" + c.sectionId() + "'");
                }
                out.put(c.sectionId(), fresh);
                continue;
            }
            SectionData migrated = migrations.migrate(c.sectionId(), d, c.currentVersion());
            try {
                out.put(c.sectionId(), c.decode(migrated.data()));
            } catch (RuntimeException e) {
                throw new PersistenceException("Failed to decode section '" + c.sectionId() + "'", e);
            }
        }
        return new LoadedCampaign(r.generation(), r.gameVersion(), out, r.problems());
    }

    @SuppressWarnings("unchecked")
    private static <T> com.google.gson.JsonElement encode(SectionCodec<T> codec, Object value) {
        return codec.encode((T) Objects.requireNonNull(value, codec.sectionId()));
    }

    /**
     * A decoded campaign.
     *
     * @param generation generation loaded
     * @param gameVersion version that wrote it
     * @param sections decoded state by section id
     * @param problems newer generations skipped during recovery
     */
    public record LoadedCampaign(long generation, String gameVersion, Map<String, Object> sections, List<String> problems) {
        /** Defensive copies. */
        public LoadedCampaign {
            sections = Map.copyOf(sections);
            problems = List.copyOf(problems);
        }

        /**
         * @param codec codec of the wanted section
         * @param <T> state type
         * @return decoded state
         */
        public <T> T get(SectionCodec<T> codec) {
            @SuppressWarnings("unchecked")
            T t = (T) sections.get(codec.sectionId());
            return t;
        }
    }
}
