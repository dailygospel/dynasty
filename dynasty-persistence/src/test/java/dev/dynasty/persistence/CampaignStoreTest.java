package dev.dynasty.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CampaignStoreTest {
    @TempDir
    Path tmp;

    static Map<String, SectionData> sections(int counter) {
        JsonObject a = new JsonObject();
        a.addProperty("counter", counter);
        JsonObject b = new JsonObject();
        b.addProperty("counter", counter);
        b.addProperty("name", "Ostrane");
        return Map.of("kingdoms", new SectionData(1, a), "economy", new SectionData(3, b));
    }

    static int counter(LoadResult r, String section) {
        return r.sections().get(section).data().getAsJsonObject().get("counter").getAsInt();
    }

    @Test
    void roundTrip() throws Exception {
        var store = new CampaignStore(tmp);
        assertFalse(store.exists());
        assertEquals(1, store.save("0.0.1", sections(7)));
        LoadResult r = store.load();
        assertEquals(1, r.generation());
        assertEquals("0.0.1", r.gameVersion());
        assertEquals(sections(7), r.sections());
        assertFalse(r.recovered());
    }

    @Test
    void emptyStoreHasNoValidSave() {
        assertThrows(NoValidSaveException.class, () -> new CampaignStore(tmp).load());
    }

    @Test
    void checksumMismatchFallsBackToPreviousGeneration() throws Exception {
        var store = new CampaignStore(tmp);
        store.save("v", sections(1));
        store.save("v", sections(2));
        Path f = genDir(2).resolve("economy.json.gz");
        byte[] bytes = Files.readAllBytes(f);
        bytes[bytes.length / 2] ^= 0x5A;
        Files.write(f, bytes);

        LoadResult r = store.load();
        assertEquals(1, r.generation());
        assertEquals(1, counter(r, "kingdoms"));
        assertTrue(r.recovered());
        assertTrue(r.problems().getFirst().contains("checksum mismatch"), r.problems().toString());
    }

    @Test
    void missingManifestIsTreatedAsInterruptedSave() throws Exception {
        var store = new CampaignStore(tmp);
        store.save("v", sections(1));
        store.save("v", sections(2));
        Files.delete(genDir(2).resolve("manifest.json"));
        LoadResult r = store.load();
        assertEquals(1, r.generation());
        // Next save cleans the uncommitted directory up and continues numbering.
        assertEquals(2, store.save("v", sections(3)));
        assertEquals(3, counter(store.load(), "economy"));
    }

    @Test
    void manifestThatIsNoTextFallsBackToPreviousGeneration() throws Exception {
        var store = new CampaignStore(tmp);
        store.save("v", sections(1));
        store.save("v", sections(2));
        // What a disk leaves behind after a power cut need not even be valid UTF-8.
        Files.write(genDir(2).resolve("manifest.json"), new byte[] {(byte) 0xC3, 0x28, (byte) 0xFF, 0x00});
        LoadResult r = store.load();
        assertEquals(1, r.generation());
        assertTrue(r.recovered());
        assertTrue(r.problems().getFirst().contains("manifest unreadable"), r.problems().toString());
    }

    @Test
    void garbageCurrentPointerStillLoadsNewestValid() throws Exception {
        var store = new CampaignStore(tmp);
        store.save("v", sections(1));
        store.save("v", sections(2));
        Files.writeString(tmp.resolve("CURRENT"), "nonsense");
        LoadResult r = store.load();
        assertEquals(2, r.generation());
    }

    @Test
    void allGenerationsCorruptThrowsWithProblems() throws Exception {
        var store = new CampaignStore(tmp);
        store.save("v", sections(1));
        Files.writeString(genDir(1).resolve("manifest.json"), "{not json");
        var e = assertThrows(NoValidSaveException.class, store::load);
        assertEquals(1, e.problems().size());
    }

    @Test
    void keepsOnlyConfiguredNumberOfGenerations() throws Exception {
        var store = new CampaignStore(tmp, 3);
        for (int i = 1; i <= 7; i++) {
            store.save("v", sections(i));
        }
        try (Stream<Path> s = Files.list(tmp.resolve("generations"))) {
            assertEquals(3, s.count());
        }
        assertEquals(7, store.load().generation());
    }

    @Test
    void rejectsBadSectionIds() {
        var store = new CampaignStore(tmp);
        assertThrows(IllegalArgumentException.class,
                () -> store.save("v", Map.of("../evil", new SectionData(1, new JsonObject()))));
    }

    private Path genDir(long gen) throws IOException {
        return tmp.resolve("generations").resolve(CampaignStore.genName(gen));
    }
}
