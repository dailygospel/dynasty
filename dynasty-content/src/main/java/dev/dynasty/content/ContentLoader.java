package dev.dynasty.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.dynasty.core.id.DynastyId;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/** Parses content files, links cross-references and collects every problem before failing. */
final class ContentLoader {
    private static final String ROOT = "/data/dynasty/";

    private final Function<String, String> reader;
    private final List<String> problems = new ArrayList<>();
    private String where = "";

    /** @param reader returns the text of a file given its path relative to {@code data/dynasty/} */
    ContentLoader(Function<String, String> reader) {
        this.reader = reader;
    }

    static String readBundled(String path) {
        try (InputStream in = ContentLoader.class.getResourceAsStream(ROOT + path)) {
            if (in == null) {
                throw new IllegalArgumentException("file not found");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    GameContent load() {
        JsonObject index = file("index.json");
        List<Good> goods = goods(index);
        Map<String, Good> byPath = new TreeMap<>();
        goods.forEach(g -> byPath.put(g.id().path(), g));
        List<Recipe> recipes = recipes(index, byPath);
        Map<Terrain, TerrainProfile> terrains = terrains(index, goods, byPath);
        List<Culture> cultures = cultures(index);
        Map<String, String> text = new TreeMap<>();
        for (String f : files(index, "lang")) {
            file(f).entrySet().forEach(e -> text.put(e.getKey(), e.getValue().getAsString()));
        }
        checkReachable(goods, recipes, terrains);
        if (!problems.isEmpty()) {
            throw new ContentException(problems);
        }
        return new GameContent(goods, recipes, terrains, cultures, text);
    }

    private List<Good> goods(JsonObject index) {
        Map<String, JsonObject> raw = new TreeMap<>();
        Map<String, GoodCategory> category = new TreeMap<>();
        for (String f : files(index, "goods")) {
            String name = f.substring(f.lastIndexOf('/') + 1).replace(".json", "").toUpperCase(Locale.ROOT);
            GoodCategory cat = parse(GoodCategory.class, name, f);
            for (Map.Entry<String, JsonElement> e : file(f).entrySet()) {
                if (raw.put(e.getKey(), e.getValue().getAsJsonObject()) != null) {
                    problems.add(f + ": duplicate good '" + e.getKey() + "'");
                }
                category.put(e.getKey(), cat);
            }
        }
        List<Good> out = new ArrayList<>();
        double court = 0;
        for (Map.Entry<String, JsonObject> e : raw.entrySet()) {
            where = "good '" + e.getKey() + "'";
            JsonObject o = e.getValue();
            List<Double> season = new ArrayList<>();
            JsonArray arr = o.has("season_yield") ? o.getAsJsonArray("season_yield") : new JsonArray();
            arr.forEach(v -> season.add(v.getAsDouble()));
            check(season.size() == 4, "season_yield needs 4 values");
            double mean = season.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            check(Math.abs(mean - 1) < 0.051, "season_yield must average 1, is " + mean);
            Good g = new Good(DynastyId.of(e.getKey()), out.size(), category.get(e.getKey()),
                    (long) num(o, "base_price", 1, 1e7), num(o, "cover_days", 1, 400), num(o, "per_capita", 0, 10),
                    opt(o, "per_soldier"), opt(o, "court_share"), opt(o, "nutrition"), num(o, "spoilage", 0, 0.5), season);
            court += g.courtShare();
            out.add(g);
        }
        where = "goods";
        check(Math.abs(court - 1) < 1e-9, "court_share must sum to 1, is " + court);
        check(out.stream().anyMatch(Good::isFood), "no food goods");
        return out;
    }

    private List<Recipe> recipes(JsonObject index, Map<String, Good> goods) {
        Map<String, Recipe> out = new TreeMap<>();
        for (String f : files(index, "recipes")) {
            for (Map.Entry<String, JsonElement> e : file(f).entrySet()) {
                where = "recipe '" + e.getKey() + "'";
                JsonObject o = e.getValue().getAsJsonObject();
                Good output = ref(goods, o.get("output").getAsString());
                Map<Integer, Recipe.Input> inputs = new TreeMap<>();
                for (Map.Entry<String, JsonElement> in : o.getAsJsonObject("inputs").entrySet()) {
                    Good g = ref(goods, in.getKey());
                    if (g != null) {
                        check(in.getValue().getAsDouble() > 0, "input amount must be > 0");
                        inputs.put(g.index(), new Recipe.Input(g, in.getValue().getAsDouble()));
                    }
                }
                check(!inputs.isEmpty(), "needs at least one input");
                if (output != null) {
                    long cost = inputs.values().stream()
                            .mapToLong(i -> (long) (i.good().basePrice() * i.amount())).sum();
                    check(cost < output.basePrice(), "loses money at base prices");
                    out.put(e.getKey(), new Recipe(DynastyId.of(e.getKey()), output, num(o, "labour", 0.01, 100),
                            List.copyOf(inputs.values())));
                }
            }
        }
        return List.copyOf(out.values());
    }

    private Map<Terrain, TerrainProfile> terrains(JsonObject index, List<Good> goods, Map<String, Good> byPath) {
        Map<Terrain, TerrainProfile> out = new EnumMap<>(Terrain.class);
        for (String f : files(index, "terrain")) {
            for (Map.Entry<String, JsonElement> e : file(f).entrySet()) {
                where = "terrain '" + e.getKey() + "'";
                Terrain t = parse(Terrain.class, e.getKey().toUpperCase(Locale.ROOT), f);
                if (t == null) {
                    continue;
                }
                JsonObject o = e.getValue().getAsJsonObject();
                Double[] yields = new Double[goods.size()];
                java.util.Arrays.fill(yields, 0.0);
                for (Map.Entry<String, JsonElement> y : o.getAsJsonObject("yields").entrySet()) {
                    Good g = ref(byPath, y.getKey());
                    if (g != null) {
                        yields[g.index()] = y.getValue().getAsDouble();
                    }
                }
                out.put(t, new TerrainProfile(t, num(o, "capacity", 0, 10), List.of(yields)));
            }
        }
        for (Terrain t : Terrain.values()) {
            if (!t.isWater() && !out.containsKey(t)) {
                problems.add("terrain '" + t.key() + "' has no profile");
            }
        }
        return out;
    }

    private List<Culture> cultures(JsonObject index) {
        Map<String, Culture> out = new TreeMap<>();
        for (String f : files(index, "cultures")) {
            String key = f.substring(f.lastIndexOf('/') + 1).replace(".json", "");
            JsonObject o = file(f);
            if (o.isEmpty()) {
                continue;
            }
            where = "culture '" + key + "'";
            Map<Terrain, Double> terrain = new EnumMap<>(Terrain.class);
            o.getAsJsonObject("preferred_terrain").entrySet().forEach(e -> {
                Terrain t = parse(Terrain.class, e.getKey().toUpperCase(Locale.ROOT), f);
                if (t != null) {
                    terrain.put(t, e.getValue().getAsDouble());
                }
            });
            Map<Trait, Double> traits = new EnumMap<>(Trait.class);
            o.getAsJsonObject("trait_weights").entrySet().forEach(e -> {
                Trait t = parse(Trait.class, e.getKey().toUpperCase(Locale.ROOT), f);
                if (t != null) {
                    traits.put(t, e.getValue().getAsDouble());
                }
            });
            Map<TroopKind, Double> muster = new EnumMap<>(TroopKind.class);
            o.getAsJsonObject("muster").entrySet().forEach(e -> {
                TroopKind t = parse(TroopKind.class, e.getKey().toUpperCase(Locale.ROOT), f);
                if (t != null) {
                    check(e.getValue().getAsDouble() > 0, "muster of " + e.getKey() + " must be positive");
                    muster.put(t, e.getValue().getAsDouble());
                }
            });
            check(muster.containsKey(TroopKind.LEVY) && muster.containsKey(TroopKind.FOOTMAN), "nobody would come when a lord calls");
            JsonObject n = o.getAsJsonObject("names");
            List<String> patterns = strings(o, "kingdom_patterns", 1);
            patterns.forEach(p -> check(p.contains("{place}") || p.contains("{clan}"), "pattern has no name: " + p));
            List<String> regionPatterns = strings(n, "region_patterns", 1);
            regionPatterns.forEach(p -> check(p.contains("{place}"), "pattern has no {place}: " + p));
            out.put(key, new Culture(DynastyId.of(key), o.get("name").getAsString(),
                    Integer.parseInt(o.get("colour").getAsString().substring(1), 16), terrain, traits, muster, patterns,
                    new Culture.Names(strings(n, "male", 16), strings(n, "female", 16), strings(n, "folk_male", 52),
                            strings(n, "folk_female", 52), strings(n, "bynames", 40), strings(n, "clan_prefixes", 8),
                            strings(n, "clan_suffixes", 6), strings(n, "place_prefixes", 12),
                            strings(n, "place_suffixes", 8), regionPatterns)));
        }
        return List.copyOf(out.values());
    }

    /** Every good must be obtainable, or its price would sit at the ceiling forever in every town. */
    private void checkReachable(List<Good> goods, List<Recipe> recipes, Map<Terrain, TerrainProfile> terrains) {
        for (Good g : goods) {
            boolean gathered = terrains.values().stream().anyMatch(t -> t.yield(g) > 0);
            boolean crafted = recipes.stream().anyMatch(r -> r.output().equals(g));
            if (!gathered && !crafted) {
                problems.add("good '" + g.id().path() + "' can be neither gathered nor crafted");
            }
        }
    }

    private List<String> files(JsonObject index, String type) {
        List<String> out = new ArrayList<>();
        JsonElement list = index.get(type);
        if (list == null) {
            problems.add("index.json: missing '" + type + "'");
        } else {
            list.getAsJsonArray().forEach(e -> out.add(e.getAsString()));
        }
        return out;
    }

    private JsonObject file(String path) {
        try {
            return JsonParser.parseString(reader.apply(path)).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException e) {
            problems.add(path + ": " + e.getMessage());
            return new JsonObject();
        }
    }

    private List<String> strings(JsonObject o, String key, int min) {
        List<String> out = new ArrayList<>();
        if (o.has(key)) {
            o.getAsJsonArray(key).forEach(e -> out.add(e.getAsString()));
        }
        check(out.size() >= min, key + " needs at least " + min + " entries");
        Set<String> unique = new HashSet<>(out);
        check(unique.size() == out.size(), key + " has duplicates");
        return out;
    }

    private Good ref(Map<String, Good> goods, String key) {
        Good g = goods.get(key);
        check(g != null, "unknown good '" + key + "'");
        return g;
    }

    private double num(JsonObject o, String key, double min, double max) {
        if (!o.has(key)) {
            problems.add(where + ": missing " + key);
            return min;
        }
        double v = o.get(key).getAsDouble();
        check(v >= min && v <= max, key + " out of range: " + v);
        return v;
    }

    private double opt(JsonObject o, String key) {
        return o.has(key) ? num(o, key, 0, 100) : 0;
    }

    private void check(boolean ok, String message) {
        if (!ok) {
            problems.add(where + ": " + message);
        }
    }

    private <E extends Enum<E>> E parse(Class<E> type, String name, String file) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            problems.add(file + ": unknown " + type.getSimpleName() + " '" + name + "'");
            return null;
        }
    }
}
