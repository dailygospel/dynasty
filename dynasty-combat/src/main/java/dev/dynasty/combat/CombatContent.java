package dev.dynasty.combat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Clip;
import dev.dynasty.combat.anim.KeyframeAnimation;
import dev.dynasty.combat.brain.Temper;
import dev.dynasty.combat.mounted.Steed;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Weapons, shields, armour and animations as read from {@code data/dynasty/combat}. Anything wrong with them is found when
 * the game starts, not in the middle of a fight.
 */
public final class CombatContent {
    private static final String ROOT = "/data/dynasty/combat/";

    private final FightRules rules;
    private final Map<String, Clip> firstPerson;
    private final Map<String, Weapon> weapons;
    private final Map<String, Guard> shields;
    private final Map<String, Armour> armours;
    private final Map<String, Gear.Piece> gear;
    private final Map<String, Steed> steeds;
    private final Map<String, Role> roles;

    private CombatContent(FightRules rules, Map<String, Clip> firstPerson, Map<String, Weapon> weapons, Map<String, Guard> shields,
                          Map<String, Armour> armours, Map<String, Gear.Piece> gear, Map<String, Steed> steeds, Map<String, Role> roles) {
        this.rules = rules;
        this.firstPerson = firstPerson;
        this.weapons = weapons;
        this.shields = shields;
        this.armours = armours;
        this.gear = gear;
        this.steeds = steeds;
        this.roles = roles;
    }

    /**
     * For weighing people against each other.
     *
     * @param role what somebody shall be like instead
     * @return the same content but for them
     */
    public CombatContent with(Role role) {
        Map<String, Role> all = new TreeMap<>(roles);
        all.put(role.id(), role);
        return new CombatContent(rules, firstPerson, weapons, shields, armours, gear, steeds, Collections.unmodifiableMap(all));
    }

    /**
     * Reads what ships with DYNASTY.
     *
     * @return the content
     * @throws IllegalArgumentException naming the entry at fault
     */
    public static CombatContent loadBundled() {
        Map<String, Clip> clips = clips("humanoid.animation.json");
        Map<String, Moveset> movesets = new TreeMap<>();
        Map<String, Weapon> weapons = new TreeMap<>();
        Map<String, Guard> shields = new TreeMap<>();
        Map<String, Armour> armours = new TreeMap<>();
        Map<String, Gear.Piece> gear = new TreeMap<>();
        Map<String, Steed> steeds = new TreeMap<>();
        Map<String, Role> roles = new TreeMap<>();
        each("movesets.json", (id, o) -> movesets.put(id, moveset(id, o, clips)));
        each("weapons.json", (id, o) -> {
            JsonObject g = o.getAsJsonObject("guard");
            weapons.put(id, new Weapon(id, WeaponClass.valueOf(text(o, "class").toUpperCase(Locale.ROOT)),
                    new Damage(byType(o.getAsJsonObject("damage"))), num(o, "haft"), num(o, "reach"), num(o, "girth"),
                    Optional.ofNullable(g).map(CombatContent::guard), known(movesets, text(o, "moves")),
                    o.has("couched") && o.get("couched").getAsBoolean()));
        });
        each("shields.json", (id, o) -> shields.put(id, guard(o)));
        each("armours.json", (id, o) -> armours.put(id, new Armour(id, byType(o.getAsJsonObject("resistances")), num(o, "poise"))));
        each("gear.json", (id, o) -> gear.put(id, new Gear.Piece(known(armours, id), num(o, "burden"), Grade.PLAIN)));
        Gear.KINDS.forEach(k -> known(gear, k));
        each("steeds.json", (id, o) -> steeds.put(id, new Steed(id, num(o, "health"), num(o, "speed"), num(o, "acceleration"), num(o, "weight"), known(armours, text(o, "armour")))));
        each("roles.json", (id, o) -> {
            Optional<String> shield = Optional.ofNullable(o.get("shield")).map(JsonElement::getAsString);
            shield.ifPresent(k -> known(shields, k));
            JsonObject t = o.getAsJsonObject("temper");
            List<String> spells = new ArrayList<>();
            if (o.has("spells")) {
                o.getAsJsonArray("spells").forEach(e -> spells.add(e.getAsString()));
            }
            roles.put(id, new Role(id, known(weapons, text(o, "weapon")), shield, known(armours, text(o, "armour")), num(o, "health"),
                    num(o, "speed"), num(o, "size"),
                    Role.Side.valueOf(text(o, "side").toUpperCase(Locale.ROOT)),
                    o.has("nature") ? Role.Nature.valueOf(text(o, "nature").toUpperCase(Locale.ROOT)) : Role.Nature.LIVING, (int) num(o, "looks"), spells,
                    Optional.ofNullable(o.get("steed")).map(e -> known(steeds, e.getAsString())),
                    Optional.ofNullable(o.get("sidearm")).map(e -> known(weapons, e.getAsString())), new Temper((int) num(t, "reaction"), num(t, "defence"), num(t, "timing"),
                    num(t, "dodging"), num(t, "aggression"), num(t, "heavy"), (int) num(t, "combo"))));
        });
        return new CombatContent(new FightRules(clips), clips("first_person.animation.json"), Collections.unmodifiableMap(weapons),
                Collections.unmodifiableMap(shields), Collections.unmodifiableMap(armours), Collections.unmodifiableMap(gear),
                Collections.unmodifiableMap(steeds), Collections.unmodifiableMap(roles));
    }

    private static Moveset moveset(String id, JsonObject o, Map<String, Clip> clips) {
        List<Move> sweeps = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("sweeps")) {
            sweeps.add(move(e.getAsJsonObject(), false, clips));
        }
        return new Moveset(id, known(clips, text(o, "stance")), known(clips, text(o, "block")), sweeps,
                move(o.getAsJsonObject("advance"), false, clips), move(o.getAsJsonObject("retreat"), false, clips),
                move(o.getAsJsonObject("heavy"), true, clips));
    }

    private static Move move(JsonObject o, boolean heavy, Map<String, Clip> clips) {
        Clip clip = known(clips, text(o, "animation"));
        DamageType type = o.has("type") ? DamageType.valueOf(text(o, "type").toUpperCase(Locale.ROOT)) : null;
        return new Move(clip.name(), heavy, clip, clip.hasMarker("charge") ? ticks(clip.marker("charge")) : 0,
                ticks(clip.marker("active_start")), ticks(clip.marker("active_end")), ticks(clip.marker("combo")), ticks(clip.length()),
                num(o, "stamina"), num(o, "force"), num(o, "poise_damage"), num(o, "guard_damage"), num(o, "lunge"),
                o.has("left") && o.get("left").getAsBoolean() ? Bone.HAND_L : Bone.HAND_R, type);
    }

    private static int ticks(double seconds) {
        return (int) Math.round(seconds * Move.TICKS);
    }

    private static Guard guard(JsonObject o) {
        return new Guard(num(o, "arc"), num(o, "stability"), num(o, "leak"), o.get("stops_arrows").getAsBoolean());
    }

    private static Map<DamageType, Double> byType(JsonObject o) {
        Map<DamageType, Double> m = new EnumMap<>(DamageType.class);
        o.entrySet().forEach(e -> m.put(DamageType.valueOf(e.getKey().toUpperCase(Locale.ROOT)), e.getValue().getAsDouble()));
        return m;
    }

    private static Map<String, Clip> clips(String file) {
        Map<String, Clip> out = new TreeMap<>();
        try (Reader in = open(file)) {
            KeyframeAnimation.parseFile(in).forEach((name, a) -> out.put(name, new Clip(a)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Collections.unmodifiableMap(out);
    }

    private interface Entry {
        void read(String id, JsonObject o);
    }

    private static void each(String file, Entry entry) {
        try (Reader in = open(file)) {
            for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                try {
                    entry.read(e.getKey(), e.getValue().getAsJsonObject());
                } catch (IllegalArgumentException | IllegalStateException | NullPointerException | ClassCastException x) {
                    throw new IllegalArgumentException(file + ", '" + e.getKey() + "': " + x.getMessage(), x);
                }
            }
        } catch (IOException | JsonParseException e) {
            throw new IllegalArgumentException(file + ": " + e.getMessage(), e);
        }
    }

    private static Reader open(String file) {
        InputStream in = CombatContent.class.getResourceAsStream(ROOT + file);
        if (in == null) {
            throw new IllegalArgumentException("Missing " + ROOT + file);
        }
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }

    private static String text(JsonObject o, String key) {
        if (!o.has(key)) {
            throw new IllegalArgumentException("missing " + key);
        }
        return o.get(key).getAsString();
    }

    private static double num(JsonObject o, String key) {
        if (!o.has(key)) {
            throw new IllegalArgumentException("missing " + key);
        }
        return o.get(key).getAsDouble();
    }

    private static <T> T known(Map<String, T> all, String key) {
        T t = all.get(key);
        if (t == null) {
            throw new IllegalArgumentException("unknown '" + key + "'");
        }
        return t;
    }

    /** @return what every fighter shares */
    public FightRules rules() {
        return rules;
    }

    /** @return animations as seen through the fighter's own eyes, by the same names as in {@link FightRules#clips()} */
    public Map<String, Clip> firstPerson() {
        return firstPerson;
    }

    /** @return weapons by id */
    public Map<String, Weapon> weapons() {
        return weapons;
    }

    /**
     * @param id weapon id
     * @return the weapon
     * @throws IllegalArgumentException if unknown
     */
    public Weapon weapon(String id) {
        return known(weapons, id);
    }

    /** @return shields by id */
    public Map<String, Guard> shields() {
        return shields;
    }

    /**
     * @param id armour id
     * @return the armour
     * @throws IllegalArgumentException if unknown
     */
    public Armour armour(String id) {
        return known(armours, id);
    }

    /**
     * @param kind one of {@link Gear#KINDS}
     * @param grade how well it is made
     * @return such a piece for a player
     * @throws IllegalArgumentException if nobody makes that kind
     */
    public Gear.Piece gear(String kind, Grade grade) {
        Gear.Piece p = known(gear, kind);
        return new Gear.Piece(p.armour(), p.burden(), grade);
    }

    /** @return horses by id */
    public Map<String, Steed> steeds() {
        return steeds;
    }

    /** @return kinds of fighters by id */
    public Map<String, Role> roles() {
        return roles;
    }

    /**
     * @param role kind of fighter
     * @return what it holds and wears
     */
    public Loadout loadout(Role role) {
        return new Loadout(role.weapon(), role.shield().map(shields::get), role.armour());
    }
}
