package dev.dynasty.strategy.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Same seed, same world; and saving never changes the future. */
class DeterminismTest {
    /**
     * Fixture save written by schema version 1 of every section (seed 7, 4096 blocks, day 60). Never regenerate it for
     * a newer schema: add a new fixture and a migration instead.
     */
    private static final String FIXTURE = "saves/v1";
    private static final Path GOLDEN = Path.of("src/test/resources/golden-worlds.txt");

    @TempDir
    Path dir;

    private CampaignSaves saves(Path root) {
        return new CampaignSaves(new CampaignStore(root), Worlds.CONTENT, "test");
    }

    private Map<String, String> print(Simulation s) {
        CampaignSaves c = saves(dir.resolve("unused"));
        return c.fingerprint(c.snapshot(s));
    }

    @Test
    void sameSeedGivesByteIdenticalWorlds() {
        Map<String, String> a = print(Worlds.create(Worlds.small(11)));
        assertEquals(a, print(Worlds.create(Worlds.small(11))));
        assertNotEquals(a.get("continent"), print(Worlds.create(Worlds.small(12))).get("continent"));
    }

    @Test
    void savingAndLoadingDoesNotChangeTheFuture() throws Exception {
        // Odd tick counts, so the save lands mid-day and mid-week.
        long before = 400L * CampaignDate.HOURS_PER_DAY + 7;
        long after = 500L * CampaignDate.HOURS_PER_DAY + 3;
        Simulation straight = Worlds.create(Worlds.small(5));
        straight.advance(before + after);

        Simulation first = Worlds.create(Worlds.small(5));
        first.advance(before);
        saves(dir).write(saves(dir).snapshot(first));
        Simulation resumed = saves(dir).load(new SimpleEventBus());
        assertEquals(print(first), print(resumed));
        resumed.advance(after);
        assertEquals(print(straight), print(resumed));
    }

    /**
     * Golden snapshots of default campaigns: they catch any accidental change to generation, and any difference between
     * platforms. After an intended change, run the test with {@code -Dgolden.update=true} and review the new maps.
     */
    @Test
    void goldenWorldsAreUnchanged() throws IOException {
        StringBuilder b = new StringBuilder();
        for (long seed = 1; seed <= 3; seed++) {
            Simulation s = Worlds.create(CampaignSettings.standard(seed));
            s.advance(CampaignDate.TICKS_PER_YEAR);
            for (Map.Entry<String, String> e : new TreeMap<>(print(s)).entrySet()) {
                b.append(seed).append(' ').append(e.getKey()).append(' ').append(e.getValue()).append('\n');
            }
        }
        if (Boolean.getBoolean("golden.update")) {
            Files.writeString(GOLDEN, b);
        }
        assertEquals(Files.readString(GOLDEN), b.toString());
    }

    @Test
    void versionOneFixtureStillLoads() throws Exception {
        Path source = Path.of("src/test/resources", FIXTURE);
        if (Boolean.getBoolean("fixture.create")) {
            Simulation s = Worlds.create(Worlds.small(7));
            s.advance(60L * CampaignDate.HOURS_PER_DAY);
            CampaignSaves c = saves(source);
            c.write(c.snapshot(s));
            Files.writeString(source.resolve("fingerprint.txt"), c.fingerprint(c.snapshot(s)).toString(), StandardCharsets.UTF_8);
        }
        Simulation s = saves(source).load(new SimpleEventBus());
        assertEquals(60, s.state().day());
        // Sections added since, such as travel, start fresh; everything the save knew must read as it was written.
        Map<String, String> known = print(s);
        assertEquals(unchanged(source), sorted(known, UNCHANGED));
        assertEquals(false, s.state().relations().isEmpty());
        assertEquals(false, s.state().parties().isEmpty());
        s.advance(CampaignDate.TICKS_PER_YEAR);
        assertEquals(java.util.List.of(), dev.dynasty.strategy.sim.Invariants.violations(s.state()));
    }

    /** Sections whose saved form is still what it was in the first version. */
    private static final java.util.Set<String> UNCHANGED = java.util.Set.of("clock", "continent", "realms", "lords", "settlements", "economy", "chronicle");

    private static Map<String, String> sorted(Map<String, String> prints, java.util.Set<String> keep) {
        Map<String, String> out = new TreeMap<>(prints);
        out.keySet().retainAll(keep);
        return out;
    }

    private static Map<String, String> unchanged(Path source) throws IOException {
        Map<String, String> then = new TreeMap<>();
        for (String e : Files.readString(source.resolve("fingerprint.txt")).replaceAll("[{} ]", "").split(",")) {
            then.put(e.substring(0, e.indexOf('=')), e.substring(e.indexOf('=') + 1));
        }
        return sorted(then, UNCHANGED);
    }

    /** Written in the middle of a war by the last version that knew neither sieges nor treaties. */
    @Test
    void aWarFromBeforeTheSiegesGoesOn() throws Exception {
        Path source = Path.of("src/test/resources/saves/v2");
        Simulation s = saves(source).load(new SimpleEventBus());
        assertEquals(unchanged(source), sorted(print(s), UNCHANGED));
        var war = s.state().wars().values().stream().filter(w -> w.open()).findFirst().orElseThrow();
        assertEquals(war.attacker(), war.lead());
        assertEquals(1, s.state().battles().size());
        assertEquals(false, s.state().aftermaths().isEmpty());
        assertEquals(java.util.List.of(), dev.dynasty.strategy.sim.Invariants.violations(s.state()));
        s.advance(CampaignDate.TICKS_PER_YEAR);
        assertEquals(java.util.List.of(), dev.dynasty.strategy.sim.Invariants.violations(s.state()));
    }
}
