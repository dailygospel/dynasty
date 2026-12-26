package dev.dynasty.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Grade;
import dev.dynasty.content.TroopKind;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Background;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Meal;
import dev.dynasty.rpg.character.Perk;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.rpg.crime.Loot;
import dev.dynasty.rpg.magic.Spell;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.story.Audit;
import dev.dynasty.rpg.story.Check;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.story.Gamble;
import dev.dynasty.rpg.story.Lead;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.rpg.story.Scenes;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.rpg.work.Depth;
import dev.dynasty.rpg.work.Enchantment;
import dev.dynasty.rpg.work.Smithing;
import dev.dynasty.rpg.work.Tale;
import dev.dynasty.rpg.work.Tales;
import dev.dynasty.rpg.work.Toil;
import dev.dynasty.rpg.work.Ware;
import dev.dynasty.strategy.economy.TaxPolicy;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Backgrounds, perks, spells, soldiers, stories and conversations as read from {@code data/dynasty/rpg}. References between
 * them are checked when the game starts.
 *
 * @param backgrounds backgrounds by id
 * @param perks perks by id
 * @param spells spells by id
 * @param troops soldiers by id
 * @param companions companions by id
 * @param quests stories by id
 * @param dialogues conversations by id
 * @param shops wares by shop
 * @param smithing what a smith can do
 * @param leads what else there is to do, by id, the most important first
 * @param goods trade goods a traveller can deal in, by path, with their weight in the pack
 * @param meals meals by id, the plainest first
 * @param loot what people keep in barrels and chests
 * @param horses names for horses
 * @param tales what notices are about
 * @param enchantments what can be worked into Masterwork gear, by id
 * @param toils work for one's own hands, by id, the simplest first
 * @param depths who lives under the land, by kind of place
 * @param scenes where the stories of the peoples take place, and who is there
 */
public record RpgContent(Map<String, Background> backgrounds, Map<String, Perk> perks, Map<String, Spell> spells, Map<String, Troop> troops,
                         Map<String, CompanionProfile> companions, Map<String, Quest> quests, Map<String, Dialogue> dialogues,
                         Map<String, List<Ware>> shops, Smithing smithing, Map<String, Lead> leads, Map<String, Integer> goods, Map<String, Meal> meals, Loot loot, List<String> horses,
                         Tales tales, Map<String, Enchantment> enchantments, Map<String, Toil> toils, Map<String, Depth> depths, Scenes scenes) {
    private static final String ROOT = "/data/dynasty/rpg/";
    private static final List<String> TALKS = List.of(
            "arrest", "beacon_fire", "brannoc", "cael", "caldren", "captain", "captive", "cassian", "cell", "cohort_standard", "coin_church", "coin_exchange", "coin_smithy", "corin", "corvane",
            "crown", "dace", "decimus", "esmeray", "evander", "found", "grain", "grove", "guard", "hale", "hob", "idris", "innkeeper", "isolde", "journal", "ketil", "letter", "lord", "maelis",
            "magister", "marcia", "marshal", "maud", "merchant", "mine_heart", "mint_die", "oath_ring", "odo", "orm", "otho", "pell", "pell_purse", "perrin", "petro", "pim", "prelate", "priest",
            "prisoner", "provost", "reeve", "roll", "rook", "sallow", "seal", "servant", "shard", "shard_barrow", "shard_lord", "shard_vault", "shard_well", "shieldmate", "signal_fire", "sigrun", "smith", "soldier",
            "steward", "tamsin", "tome", "trooper", "vane", "vesper", "villager", "wanted", "watch", "wren", "ysolt", "yusra");

    /**
     * Reads what ships with DYNASTY.
     *
     * @return the content
     * @throws IllegalArgumentException naming the entry at fault
     */
    public static RpgContent loadBundled() {
        Map<String, Background> backgrounds = new LinkedHashMap<>();
        Map<String, Perk> perks = new LinkedHashMap<>();
        Map<String, Spell> spells = new LinkedHashMap<>();
        Map<String, Troop> troops = new LinkedHashMap<>();
        Map<String, CompanionProfile> companions = new LinkedHashMap<>();
        Map<String, Quest> quests = new LinkedHashMap<>();
        Map<String, Dialogue> dialogues = new LinkedHashMap<>();
        Map<String, List<Ware>> shops = new LinkedHashMap<>();
        Map<String, Lead> leads = new LinkedHashMap<>();
        Map<String, Integer> goods = new LinkedHashMap<>();
        Map<String, Meal> meals = new LinkedHashMap<>();
        each("spells.json", (id, e) -> spells.put(id, spell(id, e.getAsJsonObject())));
        each("backgrounds.json", (id, e) -> {
            JsonObject o = e.getAsJsonObject();
            List<String> known = strings(o, "spells");
            known.forEach(s -> known(spells, s));
            backgrounds.put(id, new Background(id, text(o, "title"), text(o, "text"), numbers(Attribute.class, o.getAsJsonObject("attributes")),
                    numbers(Skill.class, o.getAsJsonObject("skills")), known, strings(o, "items"), o.get("purse").getAsLong()));
        });
        each("perks.json", (id, e) -> {
            JsonObject o = e.getAsJsonObject();
            Map<Boon, Double> boons = new EnumMap<>(Boon.class);
            o.getAsJsonObject("boons").entrySet().forEach(b -> boons.put(named(Boon.class, b.getKey()), b.getValue().getAsDouble()));
            Skill skill = named(Skill.class, id.substring(0, id.indexOf('/')));
            // Two that follow each other in the file are a pair.
            int before = (int) perks.values().stream().filter(p -> p.skill() == skill).count();
            perks.put(id, new Perk(id, skill, before / 2, text(o, "title"), text(o, "text"), boons));
        });
        each("troops.json", (id, e) -> {
            JsonObject o = e.getAsJsonObject();
            troops.put(id, new Troop(id, text(o, "title"), text(o, "role"), "dynasty:" + text(o, "culture"), named(TroopKind.class, text(o, "kind")), o.get("tier").getAsInt(), o.get("bounty").getAsLong(),
                    o.get("wage").getAsLong(), strings(o, "next"), o.get("experience").getAsInt(), o.get("promotion").getAsLong(), or(o, "order")));
        });
        troops.values().forEach(t -> t.next().forEach(n -> {
            require(known(troops, n).culture().equals(t.culture()) && troops.get(n).order().equals(t.order()) && troops.get(n).tier() == t.tier() + 1, n + " does not follow " + t.id());
            require(t.experience() > 0 && t.promotion() > 0, t.id() + " rises for nothing");
        }));
        troops.values().forEach(t -> require(t.kind().tier() == t.tier(), t.id() + " has the wrong rank for its kind"));
        each("quests.json", (id, e) -> quests.put(id, quest(id, e.getAsJsonObject())));
        each("companions.json", (id, e) -> {
            JsonObject o = e.getAsJsonObject();
            companions.put(id, new CompanionProfile(id, text(o, "name"), text(o, "title"), text(o, "role"), text(o, "text"),
                    known(quests, text(o, "quest")).id(), leanings(o, "likes"), leanings(o, "dislikes"), talents(o)));
        });
        each("shops.json", (id, e) -> {
            List<Ware> wares = new ArrayList<>();
            for (JsonElement w : e.getAsJsonArray()) {
                JsonObject o = w.getAsJsonObject();
                wares.add(new Ware(o.has("item") ? text(o, "item") : "", o.has("spell") ? known(spells, text(o, "spell")).id() : "", o.has("horse") ? text(o, "horse") : "",
                        o.get("price").getAsLong(), o.has("rank") ? named(Rank.class, text(o, "rank")) : Rank.WANDERER));
            }
            shops.put(id, List.copyOf(wares));
        });
        each("leads.json", (id, e) -> {
            JsonObject o = e.getAsJsonObject();
            leads.put(id, new Lead(id, checks(o, "when"), text(o, "text"), text(o, "how"), text(o, "mark")));
        });
        each("meals.json", (id, e) -> {
            JsonObject o = e.getAsJsonObject();
            meals.put(id, new Meal(id, meals.size(), strings(o, "items"), o.get("minutes").getAsInt(), num(o, "mending"),
                    o.has("health") ? num(o, "health") : 0, o.has("stamina") ? num(o, "stamina") : 0));
        });
        JsonObject market = file("market.json");
        market.getAsJsonArray("goods").forEach(g -> goods.put(g.getAsString(), market.getAsJsonObject("weight").get(g.getAsString()).getAsInt()));
        for (String id : TALKS) {
            try {
                dialogues.put(id, dialogue(id, file("dialogue/" + id + ".json")));
            } catch (IllegalArgumentException | IllegalStateException | NullPointerException x) {
                throw new IllegalArgumentException("dialogue '" + id + "': " + x.getMessage(), x);
            }
        }
        RpgContent all = new RpgContent(backgrounds, perks, spells, troops, companions, quests, dialogues, shops, smithing(file("smithing.json")), leads, goods, meals, loot(file("loot.json")),
                List.copyOf(strings(file("horses.json"), "names")), tales(file("work.json")), enchantments(file("crafts.json")), toils(file("crafts.json")), depths(file("depths.json")), scenes(file("scenes.json")));
        all.check();
        return all;
    }

    /** Keeps the order of the files, which is the order things are shown in. */
    public RpgContent {
        backgrounds = Collections.unmodifiableMap(backgrounds);
        perks = Collections.unmodifiableMap(perks);
        spells = Collections.unmodifiableMap(spells);
        troops = Collections.unmodifiableMap(troops);
        companions = Collections.unmodifiableMap(companions);
        quests = Collections.unmodifiableMap(quests);
        dialogues = Collections.unmodifiableMap(dialogues);
        shops = Collections.unmodifiableMap(shops);
        leads = Collections.unmodifiableMap(leads);
        goods = Collections.unmodifiableMap(goods);
        meals = Collections.unmodifiableMap(meals);
        enchantments = Collections.unmodifiableMap(enchantments);
        toils = Collections.unmodifiableMap(toils);
        depths = Collections.unmodifiableMap(depths);
    }

    /**
     * @param skill skill
     * @return the perks it offers, pair after pair
     */
    public List<Perk> perks(Skill skill) {
        return perks.values().stream().filter(p -> p.skill() == skill).toList();
    }

    /**
     * @param item id of something edible
     * @return the meal it makes; the plainest if nobody ever gave it a thought
     */
    public Meal meal(String item) {
        return meals.values().stream().filter(m -> m.items().contains(item)).findFirst().orElseGet(() -> meals.values().iterator().next());
    }

    /** Deeds must name things that exist, and every goal must be reachable by some deed or by the world. */
    private void check() {
        for (Skill s : Skill.values()) {
            require(perks(s).size() == Skill.PERKS, s.key() + " needs " + Skill.PERKS + " perks to choose from");
        }
        require(meals.values().stream().filter(m -> m.items().isEmpty()).count() == 1 && meals.values().iterator().next().items().isEmpty(),
                "the first meal, and only that, stands for any food without a name");
        List<Deed> all = new ArrayList<>();
        quests.values().forEach(q -> {
            all.addAll(q.reward());
            q.stages().forEach(s -> all.addAll(s.after()));
        });
        for (Dialogue d : dialogues.values()) {
            for (Dialogue.Node n : d.nodes().values()) {
                all.addAll(n.deeds());
                n.choices().forEach(c -> {
                    all.addAll(c.deeds());
                    c.gamble().ifPresent(g -> all.addAll(g.cost()));
                });
            }
        }
        for (Deed d : all) {
            switch (d.verb()) {
                case "start", "finish", "fail" -> known(quests, d.args().get(0));
                case "stage" -> require(known(quests, d.args().get(0)).index(d.args().get(1)) >= 0, "unknown stage in " + d);
                case "teach" -> known(spells, d.args().get(0));
                case "join", "leave", "recall" -> known(companions, d.args().get(0));
                case "shop" -> known(shops, d.args().get(0));
                case "award" -> known(smithing.storied(), d.args().get(0));
                case "approve" -> {
                    known(companions, d.args().get(0));
                    d.number(1);
                }
                case "mood" -> named(CompanionProfile.Leaning.class, d.args().get(0));
                case "seat" -> require(d.args().get(0).equals("castle") || d.args().get(0).equals("town"), "no such seat: " + d);
                case "tax" -> named(TaxPolicy.class, d.args().get(0));
                case "practise" -> named(Skill.class, d.args().get(0));
                case "coin", "renown", "honour", "influence", "relation", "gift" -> d.number(0);
                case "give", "take" -> d.number(1);
                case "favour" -> {
                    require(troops.values().stream().anyMatch(t -> t.culture().equals("dynasty:" + d.args().get(0))), "nobody is called " + d.args().get(0));
                    d.number(1);
                }
                case "enrol" -> require(!order(d.args().get(0)).isEmpty(), "no such order: " + d);
                default -> {
                }
            }
        }
        depths.values().forEach(d -> known(smithing.storied(), d.award()));
        scenes.parts().values().forEach(p -> known(dialogues, p.talk()));
        for (Deed d : all) {
            if (d.verb().equals("cue") && d.args().get(0).startsWith("fight/")) {
                known(scenes.fights(), d.args().get(0).substring("fight/".length()));
            }
        }
        // Whatever is found or handed over has something to say for itself, and nobody asks about a tale that is not told.
        for (Map.Entry<String, Contract.Kind> e : Map.of("letter", Contract.Kind.LETTER, "found", Contract.Kind.SEARCH).entrySet()) {
            List<String> told = tales.all().get(e.getValue()).stream().map(Tale::id).toList();
            List<Dialogue.Way> ways = dialogues.get(e.getKey()).greetings();
            require(ways.size() == told.size() && ways.stream().flatMap(w -> w.when().stream()).allMatch(c -> told.contains(c.subject().substring(c.subject().indexOf(':') + 1))),
                    "dialogue '" + e.getKey() + "' does not go with its tales");
        }
        List<String> problems = Audit.of(this).problems();
        require(problems.isEmpty(), String.join("\n", problems));
    }

    /**
     * @param culture culture id
     * @return its soldiers, lowest rank first
     */
    public List<Troop> troops(String culture) {
        return troops.values().stream().filter(t -> t.culture().equals(culture) && t.order().isEmpty()).sorted(java.util.Comparator.comparingInt(Troop::tier)).toList();
    }

    /**
     * @param order an order that trains its own
     * @return those it lends out, lowest rank first
     */
    public List<Troop> order(String order) {
        return troops.values().stream().filter(t -> t.order().equals(order)).sorted(java.util.Comparator.comparingInt(Troop::tier)).toList();
    }

    private static Map<String, Integer> talents(JsonObject o) {
        Map<String, Integer> out = new HashMap<>();
        o.getAsJsonObject("talents").entrySet().forEach(e -> out.put(e.getKey(), e.getValue().getAsInt()));
        return out;
    }

    private static Set<CompanionProfile.Leaning> leanings(JsonObject o, String key) {
        return strings(o, key).stream().map(s -> named(CompanionProfile.Leaning.class, s)).collect(java.util.stream.Collectors.toSet());
    }

    private static Spell spell(String id, JsonObject o) {
        JsonObject b = o.getAsJsonObject("bolt");
        Optional<Spell.Bolt> bolt = Optional.ofNullable(b).map(x -> new Spell.Bolt(named(DamageType.class, text(x, "type")), num(x, "harm"), num(x, "speed"),
                num(x, "drop"), num(x, "range"), num(x, "burst"), num(x, "poise"), num(x, "guard"), (int) num(x, "pierce"), num(x, "burning"), num(x, "chill")));
        Map<String, Double> measures = new HashMap<>();
        if (o.has("measures")) {
            o.getAsJsonObject("measures").entrySet().forEach(e -> measures.put(e.getKey(), e.getValue().getAsDouble()));
        }
        return new Spell(id, text(o, "title"), text(o, "text"), named(Skill.class, text(o, "school")), num(o, "mana"), (int) num(o, "needs"), text(o, "gesture"),
                num(o, "pace"), named(Spell.Shape.class, text(o, "shape")), bolt, measures, Integer.parseInt(text(o, "colour").substring(1), 16));
    }

    private static Smithing smithing(JsonObject o) {
        Map<Grade, Smithing.Step> steps = new EnumMap<>(Grade.class);
        o.getAsJsonObject("steps").entrySet().forEach(e -> {
            JsonObject s = e.getValue().getAsJsonObject();
            steps.put(named(Grade.class, e.getKey()), new Smithing.Step(text(s, "material"), (int) num(s, "count"), named(Rank.class, text(s, "rank")), num(s, "price")));
        });
        Map<String, Smithing.Piece> pieces = new LinkedHashMap<>();
        o.getAsJsonObject("pieces").entrySet().forEach(e -> {
            JsonObject p = e.getValue().getAsJsonObject();
            pieces.put(e.getKey(), new Smithing.Piece((long) num(p, "worth"), (int) num(p, "bulk")));
        });
        Map<String, Smithing.Storied> storied = new LinkedHashMap<>();
        o.getAsJsonObject("storied").entrySet().forEach(e -> {
            JsonObject s = e.getValue().getAsJsonObject();
            storied.put(e.getKey(), new Smithing.Storied(text(s, "item"), named(Grade.class, text(s, "grade")), text(s, "title"), text(s, "text")));
        });
        return new Smithing(steps, pieces, storied);
    }

    private static Map<String, Enchantment> enchantments(JsonObject o) {
        Map<String, Enchantment> out = new LinkedHashMap<>();
        o.getAsJsonObject("enchantments").entrySet().forEach(e -> {
            JsonObject x = e.getValue().getAsJsonObject();
            Map<Boon, Double> boons = new LinkedHashMap<>();
            x.getAsJsonObject("boons").entrySet().forEach(b -> boons.put(named(Boon.class, b.getKey()), b.getValue().getAsDouble()));
            out.put(e.getKey(), new Enchantment(e.getKey(), named(Enchantment.Place.class, text(x, "place")), text(x, "title"), text(x, "text"), (int) num(x, "needs"),
                    (int) num(x, "crystals"), num(x, "price"), boons, Integer.parseInt(text(x, "colour").substring(1), 16)));
        });
        return out;
    }

    private static Map<String, Depth> depths(JsonObject all) {
        Map<String, Depth> out = new LinkedHashMap<>();
        all.entrySet().forEach(e -> {
            String id = e.getKey();
            JsonObject o = e.getValue().getAsJsonObject();
            JsonObject c = o.getAsJsonObject("chief");
            JsonObject l = o.getAsJsonObject("lord");
            List<Depth.Peril> perils = new ArrayList<>();
            for (JsonElement p : l.getAsJsonArray("perils")) {
                JsonObject x = p.getAsJsonObject();
                perils.add(new Depth.Peril(num(x, "below"), named(Depth.Shape.class, text(x, "peril")), (int) num(x, "every"), (int) num(x, "count")));
            }
            List<Double> calls = new ArrayList<>();
            l.getAsJsonArray("calls").forEach(x -> calls.add(x.getAsDouble()));
            out.put(id, new Depth(id, text(o, "title"), text(o, "hue"), text(o, "front"), text(o, "back"), new Depth.Guard(text(c, "role"), text(c, "name")),
                    new Depth.Lord(text(l, "role"), strings(l, "names"), text(l, "help"), perils, calls), text(o, "award")));
        });
        return out;
    }

    private static Scenes scenes(JsonObject all) {
        Map<String, Scenes.Place> places = new LinkedHashMap<>();
        all.getAsJsonObject("places").entrySet().forEach(e -> {
            JsonObject o = e.getValue().getAsJsonObject();
            Scenes.Kind kind = o.has("delve") ? Scenes.Kind.DELVE : o.has("near") ? Scenes.Kind.OPEN : Scenes.Kind.INDOORS;
            places.put(e.getKey(), new Scenes.Place(e.getKey(), kind, or(o, "culture"), or(o, "site"), strings(o, "spots"), or(o, "near"), or(o, "delve"), or(o, "set")));
        });
        Map<String, Scenes.Part> parts = new LinkedHashMap<>();
        all.getAsJsonObject("parts").entrySet().forEach(e -> {
            JsonObject o = e.getValue().getAsJsonObject();
            List<List<Check>> when = new ArrayList<>();
            for (String one : text(o, "when").split("\\|")) {
                when.add(all(one));
            }
            parts.put(e.getKey(), new Scenes.Part(e.getKey(), when, text(o, "at"), o.has("right") ? o.get("right").getAsInt() : 0, o.has("back") ? o.get("back").getAsInt() : 0, or(o, "role"), or(o, "name"), or(o, "title"),
                    or(o, "item"), text(o, "talk"), or(o, "clip"), o.has("sits") && o.get("sits").getAsBoolean(), o.has("tough") ? num(o, "tough") : 0, o.has("woman") && o.get("woman").getAsBoolean()));
        });
        Map<String, Scenes.Fight> fights = new LinkedHashMap<>();
        all.getAsJsonObject("fights").entrySet().forEach(e -> {
            JsonObject o = e.getValue().getAsJsonObject();
            List<Scenes.Wave> waves = new ArrayList<>();
            for (JsonElement w : o.getAsJsonArray("waves")) {
                waves.add(new Scenes.Wave(word(w.getAsJsonObject(), "say"), strings(w.getAsJsonObject(), "who").stream().map(Scenes.Comer::parse).toList()));
            }
            fights.put(e.getKey(), new Scenes.Fight(e.getKey(), all(text(o, "when")), text(o, "at"), o.has("arrival") && o.get("arrival").getAsBoolean(), o.has("mercy") && o.get("mercy").getAsBoolean(), or(o, "hue"),
                    word(o, "ready"), word(o, "lost"), waves, strings(o, "more"), strings(o, "beside").stream().map(Scenes.Comer::parse).toList()));
        });
        return new Scenes(places, parts, fights);
    }

    private static Scenes.Word word(JsonObject o, String key) {
        List<String> w = strings(o, key);
        require(w.size() == 2, key + " needs a headline and a line");
        return new Scenes.Word(w.get(0), w.get(1));
    }

    private static String or(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : "";
    }

    /** Conditions that all have to hold, written in one line. */
    private static List<Check> all(String text) {
        List<Check> out = new ArrayList<>();
        for (String part : text.split("&")) {
            if (!part.isBlank()) {
                out.add(Check.parse(part));
            }
        }
        return out;
    }

    private static Map<String, Toil> toils(JsonObject o) {
        Map<String, Toil> out = new LinkedHashMap<>();
        o.getAsJsonObject("toils").entrySet().forEach(e -> {
            JsonObject x = e.getValue().getAsJsonObject();
            Map<String, Integer> takes = new LinkedHashMap<>();
            if (x.has("takes")) {
                x.getAsJsonObject("takes").entrySet().forEach(t -> takes.put(t.getKey(), t.getValue().getAsInt()));
            }
            out.put(e.getKey(), new Toil(e.getKey(), named(Skill.class, text(x, "skill")), (int) num(x, "needs"), num(x, "teaches"), takes,
                    x.has("gives") ? text(x, "gives") : "", x.has("pay") ? (long) num(x, "pay") : 0));
        });
        return out;
    }

    private static Loot loot(JsonObject o) {
        Map<String, Loot.Stash> stashes = new LinkedHashMap<>();
        o.getAsJsonObject("stashes").entrySet().forEach(e -> {
            JsonObject s = e.getValue().getAsJsonObject();
            List<Loot.Find> finds = new ArrayList<>();
            for (JsonElement f : s.getAsJsonArray("finds")) {
                JsonArray a = f.getAsJsonArray();
                finds.add(new Loot.Find(a.get(0).getAsString(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()));
            }
            stashes.put(e.getKey(), new Loot.Stash((int) num(s, "least"), (int) num(s, "most"), finds));
        });
        Map<String, String> kinds = new LinkedHashMap<>();
        o.getAsJsonObject("kinds").entrySet().forEach(e -> kinds.put(e.getKey(), e.getValue().getAsString()));
        Map<String, Integer> worth = new LinkedHashMap<>();
        o.getAsJsonObject("worth").entrySet().forEach(e -> worth.put(e.getKey(), e.getValue().getAsInt()));
        return new Loot(stashes, kinds, worth);
    }

    private static Tales tales(JsonObject o) {
        Map<Contract.Kind, List<Tale>> all = new EnumMap<>(Contract.Kind.class);
        o.getAsJsonObject("tales").entrySet().forEach(e -> {
            Contract.Kind kind = named(Contract.Kind.class, e.getKey());
            List<Tale> of = new ArrayList<>();
            for (JsonElement t : e.getValue().getAsJsonArray()) {
                JsonObject x = t.getAsJsonObject();
                of.add(new Tale(text(x, "id"), kind, text(x, "title"), text(x, "text"), strings(x, "goods"), x.has("band") ? x.get("band").getAsInt() : 0,
                        x.has("thing") ? text(x, "thing") : "", x.has("name") ? text(x, "name") : "", x.has("units") ? x.get("units").getAsInt() : 1));
            }
            all.put(kind, of);
        });
        return new Tales(all, strings(o, "epithets"));
    }

    private static Quest quest(String id, JsonObject o) {
        List<Quest.Stage> stages = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("stages")) {
            JsonObject s = e.getAsJsonObject();
            List<Quest.Goal> goals = new ArrayList<>();
            for (JsonElement g : s.getAsJsonArray("goals")) {
                JsonObject x = g.getAsJsonObject();
                goals.add(new Quest.Goal(text(x, "text"), text(x, "event"), x.has("count") ? x.get("count").getAsInt() : 1, text(x, "mark")));
            }
            stages.add(new Quest.Stage(text(s, "id"), text(s, "text"), goals, deeds(s, "after")));
        }
        return new Quest(id, text(o, "title"), stages, deeds(o, "reward"));
    }

    private static Dialogue dialogue(String id, JsonObject o) {
        List<Dialogue.Way> greetings = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("greetings")) {
            JsonArray g = e.getAsJsonArray();
            greetings.add(new Dialogue.Way(all(g.get(0).getAsString()), g.get(1).getAsString()));
        }
        Map<String, Dialogue.Node> nodes = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("nodes").entrySet()) {
            JsonObject n = e.getValue().getAsJsonObject();
            List<Dialogue.Choice> choices = new ArrayList<>();
            // Lines that lead to the same questions share them by name.
            JsonElement given = n.get("answers");
            for (int i = 0; i < 4 && given.isJsonPrimitive(); i++) {
                given = o.getAsJsonObject("nodes").getAsJsonObject(given.getAsString()).get("answers");
            }
            for (JsonElement a : given.getAsJsonArray()) {
                JsonObject c = a.getAsJsonObject();
                choices.add(new Dialogue.Choice(text(c, "say"), checks(c, "when"), checks(c, "needs"), deeds(c, "do"), text(c, "to"),
                        Optional.ofNullable(c.getAsJsonObject("try")).map(RpgContent::gamble)));
            }
            nodes.put(e.getKey(), new Dialogue.Node(e.getKey(), text(n, "say"), deeds(n, "do"), List.copyOf(choices),
                    n.has("gesture") ? text(n, "gesture") : ""));
        }
        return new Dialogue(id, greetings, nodes);
    }

    private static Gamble gamble(JsonObject o) {
        return new Gamble(named(Gamble.Way.class, text(o, "way")), o.get("hard").getAsInt(), text(o, "else"), deeds(o, "do"));
    }

    private static List<Check> checks(JsonObject o, String key) {
        return strings(o, key).stream().map(Check::parse).toList();
    }

    private static List<Deed> deeds(JsonObject o, String key) {
        return strings(o, key).stream().map(Deed::parse).toList();
    }

    private static List<String> strings(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        if (o.has(key)) {
            o.getAsJsonArray(key).forEach(e -> out.add(e.getAsString()));
        }
        return List.copyOf(out);
    }

    private static <E extends Enum<E>> Map<E, Integer> numbers(Class<E> type, JsonObject o) {
        Map<E, Integer> out = new EnumMap<>(type);
        o.entrySet().forEach(e -> out.put(named(type, e.getKey()), e.getValue().getAsInt()));
        return out;
    }

    private static <E extends Enum<E>> E named(Class<E> type, String key) {
        return Enum.valueOf(type, key.toUpperCase(Locale.ROOT));
    }

    private static <T> T known(Map<String, T> all, String key) {
        T t = all.get(key);
        require(t != null, "unknown '" + key + "'");
        return t;
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }

    private static String text(JsonObject o, String key) {
        require(o.has(key), "missing " + key);
        return o.get(key).getAsString();
    }

    private static double num(JsonObject o, String key) {
        require(o.has(key), "missing " + key);
        return o.get(key).getAsDouble();
    }

    private interface Entry {
        void read(String id, JsonElement e);
    }

    private static void each(String file, Entry entry) {
        for (Map.Entry<String, JsonElement> e : file(file).entrySet()) {
            try {
                entry.read(e.getKey(), e.getValue());
            } catch (IllegalArgumentException | IllegalStateException | NullPointerException | ClassCastException x) {
                throw new IllegalArgumentException(file + ", '" + e.getKey() + "': " + x.getMessage(), x);
            }
        }
    }

    private static JsonObject file(String name) {
        InputStream in = RpgContent.class.getResourceAsStream(ROOT + name);
        require(in != null, "Missing " + ROOT + name);
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (IOException | JsonParseException e) {
            throw new IllegalArgumentException(name + ": " + e.getMessage(), e);
        }
    }
}
