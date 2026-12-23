package dev.dynasty.mod.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.rpg.character.Appearance;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Puts people together who have no look of their own: skin, face, hair, clothes and what they carry, out of the pieces that
 * {@code tools/art/wardrobe.py} makes and lists in {@code people/wardrobe.json}. Whoever has the same role and number always
 * looks the same, and goes on doing so when new pieces are added, unless one of those suits them better.
 */
public final class Wardrobe {
    private static final String YOUNGER = "_cadet";
    private static @Nullable Wardrobe loaded;

    /** Seven colours from the deepest shadow to the brightest light. */
    private final Map<String, int[]> ramps = new HashMap<>();
    private final Map<String, Map<String, Double>> dyes = new HashMap<>();
    private final Set<String> dark = new HashSet<>();
    /** Pieces that look different on the soldiers of a younger house. */
    private final Set<String> cadet = new HashSet<>();
    private final Map<String, Piece> pieces = new HashMap<>();
    private final JsonObject roles;
    private final JsonObject wanderer;

    /**
     * A piece, as the table describes it.
     *
     * @param size which cut of a scarf or a satchel goes over it, if it is an outfit
     * @param covers what it hides
     * @param dyes group of colours for every slot
     * @param places where nothing else can be worn with it
     */
    private record Piece(String size, Set<String> covers, Map<String, String> dyes, Set<String> places) {
    }

    /**
     * A piece that somebody wears.
     *
     * @param name name, like {@code hat/straw}
     * @param picture name of its picture, which is the same for most
     * @param dyes colours for every slot, seven each
     */
    record Worn(String name, String picture, Map<String, int[]> dyes) {
        Worn(String name, Map<String, int[]> dyes) {
            this(name, name, dyes);
        }
    }

    /**
     * All that somebody wears.
     *
     * @param pieces pieces, their own skin first
     * @param crushed whether a hat presses down their hair
     */
    record Outfit(List<Worn> pieces, boolean crushed) {
    }

    private Wardrobe(JsonObject o) {
        o.getAsJsonObject("ramps").asMap().forEach((k, v) -> ramps.put(k, strings(v).stream().mapToInt(c -> Integer.parseInt(c, 16)).toArray()));
        o.getAsJsonObject("dyes").asMap().forEach((k, v) -> dyes.put(k, weights(v.getAsJsonObject())));
        dark.addAll(strings(o.get("dark")));
        cadet.addAll(strings(o.get("cadet")));
        o.getAsJsonObject("pieces").asMap().forEach((k, v) -> {
            JsonObject p = v.getAsJsonObject();
            Map<String, String> slots = new LinkedHashMap<>();
            if (p.has("dyes")) {
                p.getAsJsonObject("dyes").asMap().forEach((slot, group) -> slots.put(slot, group.getAsString()));
            }
            pieces.put(k, new Piece(p.has("size") ? p.get("size").getAsString() : "m", Set.copyOf(strings(p.get("covers"))), slots, Set.copyOf(strings(p.get("places")))));
        });
        roles = o.getAsJsonObject("roles");
        wanderer = o.getAsJsonObject("wanderer");
    }

    /** @return the one there is */
    public static Wardrobe get() {
        if (loaded == null) {
            try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(DynastyMod.id("people/wardrobe.json"))) {
                loaded = new Wardrobe(JsonParser.parseReader(in).getAsJsonObject());
            } catch (IOException e) {
                throw new UncheckedIOException("The wardrobe is locked", e);
            }
        }
        return loaded;
    }

    /**
     * Dresses somebody.
     *
     * @param role role of a person, or {@code wanderer_} and a past
     * @param number any number; odd ones are women wherever a role has both
     * @param arms for a wanderer the suit and the helmet they wear, see {@link Attire}; for others whose colours they wear, if not those of the oldest house of their people; empty for any
     * @param signed whether they have bound that colour around chest and arms
     * @return what they wear; empty if everybody in this role looks as they were drawn
     */
    Optional<Outfit> dress(String role, int number, String arms, boolean signed) {
        if (role.startsWith("wanderer_")) {
            return Optional.of(wanderer(role.substring(role.indexOf('_') + 1), Appearance.of(number), arms));
        }
        if (!roles.has(role)) {
            return Optional.empty();
        }
        JsonObject both = roles.getAsJsonObject(role);
        JsonObject pool = both.getAsJsonObject(both.has("women") && ((number & 1) == 1 || !both.has("men")) ? "women" : "men");
        Outfit usual = new Fate(number).dress(pool);
        List<Worn> all = new ArrayList<>(usual.pieces());
        if (arms.endsWith(YOUNGER)) {
            all.replaceAll(w -> cadet.contains(w.name()) ? new Worn(w.name(), w.name() + YOUNGER, w.dyes()) : w);
        }
        if (signed) {
            Map<String, int[]> dye = new HashMap<>(all.getFirst().dyes());
            dye.put("c", ramps.get("arms_" + arms));
            all.add(new Worn("extra/field_sign_" + pieces.get(all.getFirst().name()).size, dye));
        }
        return Optional.of(new Outfit(all, usual.crushed()));
    }

    // ---- the player

    /**
     * What a player may choose from.
     *
     * @param woman for a woman
     * @param what {@code skin, hair_colour, eyes, cloth, faces, hair} or {@code beards}
     * @return names of the choices, in order
     */
    public List<String> choices(boolean woman, String what) {
        JsonElement own = wanderer.getAsJsonObject(woman ? "women" : "men").get(what);
        return strings(own != null ? own : wanderer.get(what));
    }

    /**
     * @param past a character's past
     * @param cloth place in the list of cloths, counted from 1; 0 for the usual one
     * @return its seven colours, from shadow to light
     */
    public int[] cloth(String past, int cloth) {
        return ramps.get(clothOf(past, cloth));
    }

    /**
     * @param woman for a woman
     * @param what a list of colours, as in {@link #choices}
     * @param at place in it
     * @return its seven colours, from shadow to light
     */
    public int[] ramp(boolean woman, String what, int at) {
        return ramps.get(pick(choices(woman, what), at));
    }

    /**
     * @param random any source
     * @return somebody a player might want to be, in the clothes that go with their past
     */
    public Appearance somebody(Random random) {
        boolean woman = random.nextBoolean();
        int skin = random.nextInt(choices(woman, "skin").size());
        // Three colours go with a dark skin; grey and white are for those who ask.
        int shades = dark.contains(choices(woman, "skin").get(skin)) ? 3 : choices(woman, "hair_colour").size() - 2;
        int beards = choices(woman, "beards").size();
        return new Appearance(woman, skin, random.nextInt(shades), random.nextInt(choices(woman, "eyes").size()), random.nextInt(choices(woman, "faces").size()),
                random.nextInt(choices(woman, "hair").size()), random.nextBoolean() ? 0 : random.nextInt(beards), 0);
    }

    private String clothOf(String past, int cloth) {
        return cloth == 0 ? wanderer.getAsJsonObject("cloths").get(past).getAsString() : pick(choices(false, "cloth"), cloth - 1);
    }

    private Outfit wanderer(String past, Appearance a, String armour) {
        int cut = armour.indexOf('-');
        String suit = cut < 0 ? "" : armour.substring(0, cut);
        String helmet = armour.substring(cut + 1);
        Set<String> covers = helmet.isEmpty() ? Set.of() : pieces.get("hat/gear_" + helmet).covers;
        Map<String, int[]> own = new HashMap<>();
        own.put("skin", ramps.get(pick(choices(a.woman(), "skin"), a.skin())));
        own.put("hair", ramps.get(pick(choices(a.woman(), "hair_colour"), a.shade())));
        own.put("eyes", ramps.get(pick(choices(a.woman(), "eyes"), a.eyes())));
        Map<String, int[]> clothes = new HashMap<>(own);
        wanderer.getAsJsonObject("dyes").getAsJsonObject(past).asMap().forEach((slot, ramp) -> clothes.put(slot, ramps.get(ramp.getAsString())));
        clothes.put("a", ramps.get(clothOf(past, a.cloth())));
        List<Worn> all = new ArrayList<>();
        all.add(new Worn("outfit/" + (!suit.isEmpty() ? "gear_" + suit : (a.woman() ? "w_" : "") + "past_" + past), clothes));
        if (!covers.contains("face")) {
            all.add(new Worn("face/" + pick(choices(a.woman(), "faces"), a.face()), own));
        }
        if (!covers.contains("hair")) {
            all.add(new Worn("hair/" + pick(choices(a.woman(), "hair"), a.hair()), own));
        }
        String beard = pick(choices(a.woman(), "beards"), a.beard());
        if (!beard.isEmpty() && !covers.contains("beard")) {
            all.add(new Worn("beard/" + beard, own));
        }
        if (!helmet.isEmpty()) {
            all.add(new Worn("hat/gear_" + helmet, clothes));
        }
        return new Outfit(all, covers.contains("crown"));
    }

    private static String pick(List<String> list, int at) {
        return list.get(at % list.size());
    }

    // ---- everybody else

    /** Decides for one person. Every option draws a lot of its own, and the best one wins, so that new options change few people. */
    private final class Fate {
        private final long seed;
        private final Set<String> taken = new HashSet<>();
        private final Set<String> used = new HashSet<>();

        Fate(int number) {
            seed = number * 0x9E3779B97F4A7C15L;
        }

        private double lot(String about) {
            long h = seed ^ 0xCBF29CE484222325L;
            for (int i = 0; i < about.length(); i++) {
                h = (h ^ about.charAt(i)) * 0x100000001B3L;
            }
            h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
            h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
            return ((h ^ h >>> 32) >>> 11) * 0x1.0p-53;
        }

        private String choose(String about, Map<String, Double> options, Predicate<String> fits) {
            String best = "";
            double least = Double.MAX_VALUE;
            for (Map.Entry<String, Double> e : options.entrySet()) {
                double t = -Math.log(1 - lot(about + ":" + e.getKey())) / e.getValue();
                if (t < least && fits.test(e.getKey())) {
                    least = t;
                    best = e.getKey();
                }
            }
            return best;
        }

        private String choose(String about, JsonObject pool) {
            return choose(about, weights(pool.getAsJsonObject(about)), s -> true);
        }

        private String dye(String about, String group) {
            String fresh = choose(about, dyes.get(group), s -> !used.contains(s));
            return fresh.isEmpty() ? choose(about, dyes.get(group), s -> true) : fresh;
        }

        private String group(JsonObject pool, String what, boolean elder, boolean swarthy) {
            if (elder && what.equals("hair_colour")) {
                return "old_hair";
            }
            // A role may have colours of its own.
            return pool.has(what) ? pool.get(what).getAsString() : switch (what) {
                case "hair_colour" -> swarthy ? "dark_hair" : "hair";
                case "eyes" -> swarthy ? "dark_eyes" : "eyes";
                default -> what;
            };
        }

        Outfit dress(JsonObject pool) {
            boolean elder = lot("old") < pool.get("old").getAsDouble();
            String pre = elder ? "old_" : "";
            String skin = dye("skin", group(pool, "skin", elder, false));
            boolean swarthy = dark.contains(skin);
            Map<String, String> own = Map.of("skin", skin, "hair", dye("hair_colour", group(pool, "hair_colour", elder, swarthy)), "eyes", dye("eyes", group(pool, "eyes", elder, swarthy)));

            List<Worn> all = new ArrayList<>();
            String outfit = "outfit/" + choose("outfits", pool);
            String size = pieces.get(outfit).size;
            all.add(wear(outfit, own));
            String hat = choose("hats", pool);
            Set<String> covers = hat.isEmpty() ? Set.of() : pieces.get("hat/" + hat).covers;
            if (!covers.contains("face")) {
                all.add(wear("face/" + choose(pre + "faces", pool), own));
            }
            if (!covers.contains("hair")) {
                all.add(wear("hair/" + choose(pre + "hair", pool), own));
            }
            String beard = choose(pre + "beards", pool);
            if (!beard.isEmpty() && !covers.contains("beard")) {
                all.add(wear("beard/" + beard, own));
            }
            if (!hat.isEmpty()) {
                all.add(wear("hat/" + hat, own));
            }
            for (String what : new String[] {"wears", "carries"}) {
                String extra = choose(what, weights(pool.getAsJsonObject(what)), s -> {
                    Piece p = pieces.get("extra/" + s + "_" + size);
                    return s.isEmpty() || p != null && p.places.stream().noneMatch(taken::contains);
                });
                if (!extra.isEmpty()) {
                    all.add(wear("extra/" + extra + "_" + size, own));
                }
            }
            return new Outfit(all, covers.contains("crown"));
        }

        private Worn wear(String name, Map<String, String> own) {
            Piece p = pieces.get(name);
            taken.addAll(p.places);
            Map<String, int[]> colours = new HashMap<>();
            own.forEach((slot, ramp) -> colours.put(slot, ramps.get(ramp)));
            p.dyes.forEach((slot, group) -> {
                String ramp = dye(name + "." + slot, group);
                colours.put(slot, ramps.get(ramp));
                // Leather may be the same everywhere; cloth of one colour all over is a uniform.
                if (!slot.equals("d")) {
                    used.add(ramp);
                }
            });
            return new Worn(name, colours);
        }
    }

    private static Map<String, Double> weights(JsonObject o) {
        Map<String, Double> out = new LinkedHashMap<>();
        o.asMap().forEach((k, v) -> {
            if (v.getAsDouble() > 0) {
                out.put(k, v.getAsDouble());
            }
        });
        return out;
    }

    private static List<String> strings(@Nullable JsonElement list) {
        return list instanceof JsonArray a ? a.asList().stream().map(JsonElement::getAsString).toList() : List.of();
    }
}
