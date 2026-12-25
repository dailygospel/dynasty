package dev.dynasty.strategy.save;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.dynasty.persistence.Migration;
import dev.dynasty.persistence.MigrationRegistry;
import java.util.function.Consumer;

/** What older saves lack, and what takes its place. */
final class Migrations {
    private Migrations() {
    }

    private record Step(String sectionId, int fromVersion, Consumer<JsonObject> change) implements Migration {
        @Override
        public JsonElement migrate(JsonElement data) {
            change.accept(data.getAsJsonObject());
            return data;
        }
    }

    static MigrationRegistry registry() {
        MigrationRegistry r = new MigrationRegistry();
        r.register(new Step("war", 1, Migrations::sieges));
        r.register(new Step("diplomacy", 1, Migrations::treaties));
        r.register(new Step("diplomacy", 2, Migrations::laws));
        return r;
    }

    /** Before sieges, wars were about nothing in particular and always fought in the defender's land. */
    private static void sieges(JsonObject o) {
        each(o, "wars", w -> {
            w.addProperty("cause", "GRUDGE");
            w.add("lead", w.get("attacker"));
            w.addProperty("taken", 0);
            w.addProperty("ceded", 0);
        });
        each(o, "hosts", h -> h.addProperty("garrison", false));
        each(o, "battles", b -> b.addProperty("assault", false));
        each(o, "aftermaths", a -> a.addProperty("assault", false));
        o.add("sieges", new JsonArray());
        o.add("scars", new JsonArray());
    }

    private static void treaties(JsonObject o) {
        o.add("treaties", new JsonArray());
        o.add("weariness", new JsonArray());
    }

    /** Before anybody could wear a crown, crowns made no laws and answered envoys at once. */
    private static void laws(JsonObject o) {
        o.add("laws", new JsonArray());
        o.add("envoys", new JsonArray());
    }

    private static void each(JsonObject o, String list, Consumer<JsonObject> change) {
        o.getAsJsonArray(list).forEach(e -> change.accept(e.getAsJsonObject()));
    }
}
