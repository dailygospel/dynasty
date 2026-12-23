package dev.dynasty.mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Whoever is dressed by lot must never draw something that nobody has made. */
class WardrobeTest {
    private static final String ASSETS = "/assets/dynasty/";

    private static JsonObject wardrobe() throws IOException {
        try (InputStream in = WardrobeTest.class.getResourceAsStream(ASSETS + "people/wardrobe.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<String> missing(Stream<String> wanted) {
        return wanted.filter(p -> WardrobeTest.class.getResource(ASSETS + p) == null).toList();
    }

    @Test
    void everyPieceHasAMeshAndItsPictures() throws IOException {
        JsonObject o = wardrobe();
        assertEquals(List.of(), missing(o.getAsJsonObject("pieces").keySet().stream()
                .flatMap(n -> Stream.of("people/wardrobe/" + n + ".json", "textures/entity/wardrobe/" + n + ".png", "textures/entity/wardrobe/" + n + "_far.png"))));
    }

    @Test
    void everyHouseHasColoursForAllThatBearsThem() throws IOException {
        JsonObject o = wardrobe();
        assertFalse(o.getAsJsonArray("cadet").isEmpty());
        assertEquals(List.of(), missing(o.getAsJsonArray("cadet").asList().stream()
                .flatMap(n -> Stream.of("", "_far").map(far -> "textures/entity/wardrobe/" + n.getAsString() + "_cadet" + far + ".png"))));
        List<String> wanted = new ArrayList<>();
        for (String people : List.of("ostrane", "vaelmark", "sarith", "druhmar", "celestine", "grael")) {
            for (String arms : List.of(people, people + "_cadet")) {
                assertEquals(7, o.getAsJsonObject("ramps").getAsJsonArray("arms_" + arms).size(), arms);
                wanted.add("textures/entity/camp/standard_" + arms + ".png");
                wanted.add("textures/gui/sprites/emblem/crest_" + arms + ".png");
                for (String far : List.of("", "_far")) {
                    wanted.add("textures/entity/horse/barding_" + arms + far + ".png");
                    for (String thing : List.of("tent", "pavilion", "rack")) {
                        wanted.add("textures/entity/camp/" + thing + "_" + arms + far + ".png");
                    }
                }
            }
        }
        assertEquals(List.of(), missing(wanted.stream()));
    }
}
