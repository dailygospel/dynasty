package dev.dynasty.terrain;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/** The materials there are, block by block, and which of them each people builds with. Written by {@code tools/structures/looks.py}. */
public final class Looks {
    private static final String PATH = "/data/dynasty/blueprints/looks.json";
    private static final Looks BUNDLED = read();

    private final Map<String, Map<String, Map<String, String>>> looks = new HashMap<>();
    private final Map<String, Map<String, List<String>>> peoples = new HashMap<>();

    private Looks() {
    }

    /** @return the looks that come with the game */
    public static Looks bundled() {
        return BUNDLED;
    }

    private static Looks read() {
        try (InputStream in = Looks.class.getResourceAsStream(PATH)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + PATH);
            }
            Looks out = new Looks();
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            root.getAsJsonObject("looks").entrySet().forEach(part -> {
                Map<String, Map<String, String>> names = new HashMap<>();
                part.getValue().getAsJsonObject().entrySet().forEach(name -> {
                    Map<String, String> swaps = new HashMap<>();
                    name.getValue().getAsJsonObject().entrySet().forEach(s -> swaps.put(full(s.getKey()), full(s.getValue().getAsString())));
                    names.put(name.getKey(), Map.copyOf(swaps));
                });
                out.looks.put(part.getKey(), names);
            });
            root.getAsJsonObject("peoples").entrySet().forEach(people -> {
                Map<String, List<String>> parts = new HashMap<>();
                people.getValue().getAsJsonObject().entrySet().forEach(part -> {
                    List<String> names = new ArrayList<>();
                    for (JsonElement e : part.getValue().getAsJsonArray()) {
                        names.add(e.getAsString());
                    }
                    parts.put(part.getKey(), List.copyOf(names));
                });
                out.peoples.put(people.getKey(), parts);
            });
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String full(String block) {
        return block.indexOf(':') < 0 ? "minecraft:" + block : block;
    }

    /**
     * @param look a look
     * @return which block stands in for which, by full name; blocks that are not listed stay
     */
    public Map<String, String> swaps(Look look) {
        Map<String, String> out = new HashMap<>();
        // A later part has the last word: brick is roofing first, and only then what chimneys are made of.
        out.putAll(part("stone", look.stone()));
        out.putAll(part("timber", look.timber()));
        out.putAll(part("wall", look.wall()));
        out.putAll(part("roof", look.roof()));
        out.putAll(part("cloth", look.cloth()));
        return out;
    }

    private Map<String, String> part(String part, String name) {
        Map<String, String> m = looks.get(part).get(name);
        if (m == null) {
            throw new IllegalArgumentException("No " + part + " called " + name);
        }
        return m;
    }

    /**
     * What one settlement builds with.
     *
     * @param base walls, towers and everything that belongs to all
     * @param walls colours its people paint their houses
     * @param roofs roofing of the houses, the usual one first
     * @param crest roofing of churches and halls
     */
    record Palette(Look base, List<String> walls, List<String> roofs, String crest) {
        Look landmark() {
            return base.roofed(crest);
        }

        /** One household's choice: mostly what the neighbours have, now and then something of its own. */
        Look house(SplittableRandom rng) {
            String roof = roofs.get(rng.nextInt(3) < 2 ? 0 : rng.nextInt(roofs.size()));
            String timber = rng.nextInt(5) == 0 ? "oak" : base.timber();
            List<String> cloths = List.of("drawn", base.cloth(), base.cloth(), "red_yellow", "green_white", "blue_white");
            return new Look(base.stone(), timber, walls.get(rng.nextInt(walls.size())), roof, cloths.get(rng.nextInt(cloths.size())));
        }
    }

    /**
     * @param culture who builds
     * @param rng choices
     * @param others palettes nearby that this one should not repeat
     * @return a palette
     */
    Palette palette(String culture, SplittableRandom rng, List<Palette> others) {
        Map<String, List<String>> style = peoples.getOrDefault(culture, peoples.get(Homeland.CULTURE));
        Palette best = null;
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < 24 && least > 0; i++) {
            Palette p = draw(style, rng);
            int alike = 0;
            for (Palette o : others) {
                alike += (o.base.stone().equals(p.base.stone()) ? 2 : 0) + (o.roofs.getFirst().equals(p.roofs.getFirst()) ? 2 : 0)
                        + (o.base.timber().equals(p.base.timber()) ? 1 : 0) + (o.walls.equals(p.walls) ? 1 : 0);
            }
            if (alike < least) {
                least = alike;
                best = p;
            }
        }
        return best;
    }

    private static Palette draw(Map<String, List<String>> style, SplittableRandom rng) {
        List<String> walls = several(style.get("wall"), 1 + rng.nextInt(3), rng);
        List<String> roofs = several(style.get("roof"), 2, rng);
        Look base = new Look(one(style.get("stone"), rng), one(style.get("timber"), rng), walls.getFirst(), roofs.getFirst(), one(style.get("cloth"), rng));
        return new Palette(base, walls, roofs, one(style.get("crest"), rng));
    }

    private static String one(List<String> from, SplittableRandom rng) {
        return from.get(rng.nextInt(from.size()));
    }

    private static List<String> several(List<String> from, int count, SplittableRandom rng) {
        List<String> out = new ArrayList<>();
        Set<String> all = new HashSet<>(from);
        while (out.size() < Math.min(count, all.size())) {
            String s = one(from, rng);
            if (!out.contains(s)) {
                out.add(s);
            }
        }
        return List.copyOf(out);
    }
}
