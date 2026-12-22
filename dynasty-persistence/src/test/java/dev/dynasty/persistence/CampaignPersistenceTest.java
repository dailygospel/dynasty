package dev.dynasty.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CampaignPersistenceTest {
    record Treasury(long crowns) { }

    static final class TreasuryCodecV2 implements SectionCodec<Treasury> {
        @Override public String sectionId() { return "kingdoms"; }
        @Override public int currentVersion() { return 3; }
        @Override public JsonElement encode(Treasury v) {
            JsonObject t = new JsonObject();
            t.addProperty("crowns", v.crowns());
            JsonObject o = new JsonObject();
            o.add("treasury", t);
            o.add("laws", new JsonObject());
            return o;
        }
        @Override public Treasury decode(JsonElement d) {
            return new Treasury(d.getAsJsonObject().getAsJsonObject("treasury").get("crowns").getAsLong());
        }
    }

    @TempDir
    Path tmp;

    @Test
    void typedRoundTrip() throws Exception {
        var codec = new TreasuryCodecV2();
        var p = new CampaignPersistence(new CampaignStore(tmp), new MigrationRegistry(), "0.0.1").register(codec);
        p.save(Map.of("kingdoms", new Treasury(1234)));
        assertEquals(new Treasury(1234), p.load().get(codec));
    }

    @Test
    void oldSaveIsMigratedOnLoad() throws Exception {
        // Simulate a save written by an older build (schema v1).
        new CampaignStore(tmp).save("0.0.0", Map.of("kingdoms", MigrationRegistryTest.v1()));
        var codec = new TreasuryCodecV2();
        var migrations = new MigrationRegistry()
                .register(MigrationRegistryTest.GOLD_TO_TREASURY)
                .register(MigrationRegistryTest.ADD_LAWS);
        var p = new CampaignPersistence(new CampaignStore(tmp), migrations, "0.0.1").register(codec);
        var loaded = p.load();
        assertEquals(new Treasury(500), loaded.get(codec));
        assertEquals("0.0.0", loaded.gameVersion());
    }

    @Test
    void snapshotMustContainExactlyRegisteredSections() {
        var p = new CampaignPersistence(new CampaignStore(tmp), new MigrationRegistry(), "v").register(new TreasuryCodecV2());
        assertThrows(IllegalArgumentException.class, () -> p.save(Map.of()));
    }
}
