package dev.dynasty.terrain;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeMap;

/** The structure templates a culture builds with. */
public final class Blueprints {
    private static final List<String> SIDES = List.of("south", "west", "north", "east");

    private final TreeMap<String, Blueprint> byName = new TreeMap<>();
    private final String culture;

    private Blueprints(String culture) {
        this.culture = culture;
    }

    /**
     * Loads a culture's templates from {@code data/dynasty/blueprints/<culture>.json}, which the structure exporter
     * writes together with the templates themselves.
     *
     * @param culture culture path, e.g. {@code ostrane}
     * @return its blueprints
     */
    public static Blueprints load(String culture) {
        String path = "/data/dynasty/blueprints/" + culture + ".json";
        try (InputStream in = Blueprints.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + path);
            }
            Blueprints out = new Blueprints(culture);
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            root.entrySet().forEach(e -> {
                JsonObject o = e.getValue().getAsJsonObject();
                out.byName.put(e.getKey(), new Blueprint(culture + "/" + e.getKey(), o.get("function").getAsString(),
                        o.getAsJsonArray("size").get(0).getAsInt(), o.getAsJsonArray("size").get(1).getAsInt(),
                        o.getAsJsonArray("size").get(2).getAsInt(), o.get("sink").getAsInt(), o.get("door").getAsInt(),
                        anchors(o.getAsJsonArray("anchors"))));
            });
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Anchor> anchors(JsonArray list) {
        List<Anchor> out = new ArrayList<>();
        for (JsonElement e : list) {
            JsonArray a = e.getAsJsonArray();
            out.add(new Anchor(a.get(0).getAsString(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt(),
                    SIDES.indexOf(a.get(4).getAsString()), a.get(5).getAsBoolean()));
        }
        return out;
    }

    /**
     * @param name template name without the culture, e.g. {@code village/cottage_a}
     * @return the blueprint
     */
    public Blueprint get(String name) {
        Blueprint b = byName.get(name);
        if (b == null) {
            throw new IllegalArgumentException("No blueprint " + culture + "/" + name);
        }
        return b;
    }

    /** @return every blueprint, by name */
    public Collection<Blueprint> all() {
        return java.util.Collections.unmodifiableCollection(byName.values());
    }
}
