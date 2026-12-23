package dev.dynasty.mod;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dynasty.combat.Gear;
import dev.dynasty.rpg.RpgContent;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Whatever a smith sells or betters can be seen in the hand, in the bag and on the body, and has a name. */
class GearAssetsTest {
    private static final String ASSETS = "/assets/dynasty/";

    private static JsonObject read(String path) throws IOException {
        try (Reader in = new InputStreamReader(GearAssetsTest.class.getResourceAsStream(ASSETS + path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    private static boolean isThere(String path) {
        return GearAssetsTest.class.getResource(ASSETS + path) != null;
    }

    @Test
    void everyPieceHasAPictureInBothMakesAndAName() throws IOException {
        var smithing = RpgContent.loadBundled().smithing();
        Set<String> items = new TreeSet<>(smithing.pieces().keySet());
        List<String> missing = new ArrayList<>();
        JsonObject words = read("lang/en_us.json");
        for (String id : items) {
            String name = id.substring(id.indexOf(':') + 1);
            for (String path : List.of("items/" + name + ".json", "models/item/" + name + ".json", "models/item/" + name + "_rich.json", "textures/item/" + name + "_rich.png")) {
                if (!isThere(path)) {
                    missing.add(path);
                }
            }
        }
        smithing.steps().values().forEach(s -> items.add(s.material()));
        for (String id : items) {
            String key = "item." + id.replace(':', '.');
            if (!words.has(key)) {
                missing.add(key);
            }
        }
        assertEquals(List.of(), missing);
    }

    @Test
    void everyKindCanBeWorn() throws IOException {
        JsonObject pieces = read("people/wardrobe.json").getAsJsonObject("pieces");
        List<String> missing = new ArrayList<>();
        for (String kind : Gear.KINDS) {
            for (String make : List.of("", "fine_")) {
                for (String place : List.of("outfit/gear_", "hat/gear_")) {
                    if (!pieces.has(place + make + kind)) {
                        missing.add(place + make + kind);
                    }
                }
            }
        }
        assertEquals(List.of(), missing);
    }
}
