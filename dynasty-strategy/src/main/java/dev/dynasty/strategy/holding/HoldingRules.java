package dev.dynasty.strategy.holding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.Trait;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.magic.Rite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * What can be built, ordered and decided in a holding, from {@code holdings.json} and {@code matters.json}.
 *
 * @param buildings kinds of building by id, in the order they are shown
 * @param policies terms by policy
 * @param matters what can happen, by id
 * @param laws laws a crown can make, by id, in the order they are shown
 * @param rites rituals a crown can hold, by id, in the order they are shown
 */
public record HoldingRules(Map<String, BuildingType> buildings, Map<Policy, PolicyTerms> policies, Map<String, MatterKind> matters, Map<String, Law> laws,
                           Map<String, Rite> rites) {
    private static final String ROOT = "/data/dynasty/strategy/";

    /** Defensive copies that keep the order. */
    public HoldingRules {
        buildings = Collections.unmodifiableMap(new LinkedHashMap<>(buildings));
        policies = Collections.unmodifiableMap(new EnumMap<>(policies));
        matters = Collections.unmodifiableMap(new TreeMap<>(matters));
        laws = Collections.unmodifiableMap(new LinkedHashMap<>(laws));
        rites = Collections.unmodifiableMap(new LinkedHashMap<>(rites));
    }

    /**
     * @param id kind of building
     * @return it, if there is such a kind
     */
    public Optional<BuildingType> building(String id) {
        return Optional.ofNullable(buildings.get(id));
    }

    /**
     * Reads what ships with DYNASTY.
     *
     * @param content goods the rules may name
     * @return the rules
     */
    public static HoldingRules loadBundled(GameContent content) {
        return read(file("holdings.json"), file("matters.json"), file("laws.json"), file("rituals.json"), content);
    }

    private static JsonObject file(String name) {
        try (InputStream in = HoldingRules.class.getResourceAsStream(ROOT + name)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * @param holdings content of {@code holdings.json}
     * @param matters content of {@code matters.json}
     * @param laws content of {@code laws.json}
     * @param rituals content of {@code rituals.json}
     * @param content goods the rules may name
     * @return the rules
     */
    public static HoldingRules read(JsonObject holdings, JsonObject matters, JsonObject laws, JsonObject rituals, GameContent content) {
        Map<String, BuildingType> buildings = new LinkedHashMap<>();
        holdings.getAsJsonObject("buildings").entrySet().forEach(e -> buildings.put(e.getKey(), building(e.getKey(), e.getValue().getAsJsonObject(), content)));
        Map<Policy, PolicyTerms> policies = new EnumMap<>(Policy.class);
        JsonObject orders = holdings.getAsJsonObject("policies");
        for (Policy p : Policy.values()) {
            JsonObject o = orders.getAsJsonObject(p.key());
            policies.put(p, new PolicyTerms(boons(o), (long) number(o, "price", 0)));
        }
        Map<String, MatterKind> all = new TreeMap<>();
        matters.entrySet().forEach(e -> all.put(e.getKey(), matter(e.getKey(), e.getValue().getAsJsonObject(), content)));
        Map<String, Law> code = new LinkedHashMap<>();
        laws.entrySet().forEach(s -> s.getValue().getAsJsonObject().entrySet().forEach(e -> code.put(e.getKey(), law(e.getKey(), s.getKey(), e.getValue().getAsJsonObject()))));
        Map<String, Rite> rites = new LinkedHashMap<>();
        rituals.entrySet().forEach(e -> rites.put(e.getKey(), rite(e.getKey(), e.getValue().getAsJsonObject())));
        return new HoldingRules(buildings, policies, all, code, rites);
    }

    private static Rite rite(String id, JsonObject o) {
        return new Rite(id, o.get("title").getAsString(), (int) number(o, "aether", 0), (int) number(o, "influence", 0), (int) number(o, "gathers", 0), (int) number(o, "lasts", 0),
                o.has("curse") && o.get("curse").getAsBoolean(), o.has("wards") && o.get("wards").getAsBoolean(), boons(o));
    }

    private static Law law(String id, String subject, JsonObject o) {
        Map<Trait, Double> likes = new EnumMap<>(Trait.class);
        o.getAsJsonObject("likes").entrySet().forEach(e -> likes.put(Trait.valueOf(e.getKey().toUpperCase(Locale.ROOT)), e.getValue().getAsDouble()));
        return new Law(id, subject, o.get("title").getAsString(), boons(o), number(o, "levy", 1), likes);
    }

    private static BuildingType building(String id, JsonObject o, GameContent content) {
        Map<SettlementType, Integer> most = new EnumMap<>(SettlementType.class);
        counts(o, "most").forEach((k, v) -> most.put(SettlementType.valueOf(k.toUpperCase(Locale.ROOT)), v));
        Map<SettlementType, Map<String, Double>> plans = new EnumMap<>(SettlementType.class);
        o.getAsJsonObject("plans").entrySet().forEach(e -> {
            Map<String, Double> m = new LinkedHashMap<>();
            e.getValue().getAsJsonObject().entrySet().forEach(p -> m.put(p.getKey(), p.getValue().getAsDouble()));
            plans.put(SettlementType.valueOf(e.getKey().toUpperCase(Locale.ROOT)), Collections.unmodifiableMap(m));
        });
        return new BuildingType(id, most, plans, goods(o, "goods", content), (long) number(o, "wages", 0), (int) number(o, "hours", 24),
                (long) number(o, "upkeep", 0), boons(o), counts(o, "needs"));
    }

    private static MatterKind matter(String id, JsonObject o, GameContent content) {
        List<Demand> when = new ArrayList<>();
        if (o.has("when")) {
            o.getAsJsonArray("when").forEach(w -> when.add(Demand.parse(w.getAsString())));
        }
        List<MatterKind.Choice> choices = new ArrayList<>();
        o.getAsJsonObject("choices").entrySet().forEach(e -> {
            JsonObject c = e.getValue().getAsJsonObject();
            List<MatterKind.Outcome> outcomes = new ArrayList<>();
            c.getAsJsonObject("outcomes").entrySet().forEach(x -> outcomes.add(outcome(x.getKey(), x.getValue().getAsJsonObject(), content)));
            choices.add(new MatterKind.Choice(e.getKey(), (long) number(c, "coin", 0), goods(c, "goods", content), c.has("skill") ? c.get("skill").getAsString() : "stewardship", outcomes));
        });
        return new MatterKind(id, number(o, "weight", 1), when, choices);
    }

    private static MatterKind.Outcome outcome(String id, JsonObject o, GameContent content) {
        return new MatterKind.Outcome(id, number(o, "weight", 1), o.has("good") && o.get("good").getAsBoolean(), number(o, "prosperity", 0), number(o, "loyalty", 0),
                number(o, "security", 0), (long) number(o, "coin", 0), number(o, "people", 0), number(o, "food", 0), (int) number(o, "soldiers", 0), goods(o, "goods", content));
    }

    private static Boons boons(JsonObject o) {
        Map<Boon, Double> m = new EnumMap<>(Boon.class);
        if (o.has("boons")) {
            o.getAsJsonObject("boons").entrySet().forEach(e -> m.put(Boon.valueOf(e.getKey().toUpperCase(Locale.ROOT)), e.getValue().getAsDouble()));
        }
        return new Boons(m);
    }

    private static Map<String, Integer> goods(JsonObject o, String key, GameContent content) {
        Map<String, Integer> m = counts(o, key);
        m.keySet().forEach(g -> content.good(DynastyId.parse("dynasty:" + g)).orElseThrow(() -> new IllegalArgumentException("Unknown good " + g)));
        return m;
    }

    private static Map<String, Integer> counts(JsonObject o, String key) {
        Map<String, Integer> m = new TreeMap<>();
        if (o.has(key)) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(key).entrySet()) {
                m.put(e.getKey(), e.getValue().getAsInt());
            }
        }
        return m;
    }

    private static double number(JsonObject o, String key, double otherwise) {
        return o.has(key) ? o.get(key).getAsDouble() : otherwise;
    }
}
