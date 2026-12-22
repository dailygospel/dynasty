package dev.dynasty.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class MigrationRegistryTest {
    /** v1 {"gold": n} -> v2 {"treasury": {"crowns": n}}. */
    static final Migration GOLD_TO_TREASURY = new Migration() {
        @Override public String sectionId() { return "kingdoms"; }
        @Override public int fromVersion() { return 1; }
        @Override public JsonElement migrate(JsonElement data) {
            JsonObject o = data.getAsJsonObject();
            JsonObject t = new JsonObject();
            t.add("crowns", o.remove("gold"));
            o.add("treasury", t);
            return o;
        }
    };

    /** v2 -> v3 adds "laws": {} with default. */
    static final Migration ADD_LAWS = new Migration() {
        @Override public String sectionId() { return "kingdoms"; }
        @Override public int fromVersion() { return 2; }
        @Override public JsonElement migrate(JsonElement data) {
            data.getAsJsonObject().add("laws", new JsonObject());
            return data;
        }
    };

    static SectionData v1() {
        JsonObject o = new JsonObject();
        o.addProperty("gold", 500);
        return new SectionData(1, o);
    }

    @Test
    void runsChainInOrderWithoutMutatingInput() throws Exception {
        var reg = new MigrationRegistry().register(ADD_LAWS).register(GOLD_TO_TREASURY);
        SectionData in = v1();
        SectionData out = reg.migrate("kingdoms", in, 3);
        assertEquals(3, out.schemaVersion());
        assertEquals(500, out.data().getAsJsonObject().getAsJsonObject("treasury").get("crowns").getAsInt());
        assertEquals(true, out.data().getAsJsonObject().has("laws"));
        assertEquals(500, in.data().getAsJsonObject().get("gold").getAsInt(), "input untouched");
    }

    @Test
    void sameVersionIsNoOp() throws Exception {
        assertEquals(v1(), new MigrationRegistry().migrate("kingdoms", v1(), 1));
    }

    @Test
    void missingStepFails() {
        var reg = new MigrationRegistry().register(ADD_LAWS);
        assertThrows(PersistenceException.class, () -> reg.migrate("kingdoms", v1(), 3));
    }

    @Test
    void newerSaveIsRefused() {
        assertThrows(NewerSaveException.class, () -> new MigrationRegistry().migrate("kingdoms", new SectionData(5, new JsonObject()), 3));
    }

    @Test
    void duplicateRegistrationFails() {
        var reg = new MigrationRegistry().register(ADD_LAWS);
        assertThrows(IllegalArgumentException.class, () -> reg.register(ADD_LAWS));
    }
}
