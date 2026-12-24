package dev.dynasty.mod.holding;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Whatever the data of a holding can bring up must have words and a picture. */
class HoldingTextTest {
    private static final String DATA = "/data/dynasty/strategy/";

    private static JsonObject read(String path) throws IOException {
        try (InputStream in = HoldingTextTest.class.getResourceAsStream(path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everythingInTheDataHasWords() throws IOException {
        List<String> wanted = new ArrayList<>();
        JsonObject holdings = read(DATA + "holdings.json");
        holdings.getAsJsonObject("buildings").entrySet().forEach(e -> {
            wanted.add("dynasty.building." + e.getKey());
            wanted.add("dynasty.building." + e.getKey() + ".text");
            JsonObject b = e.getValue().getAsJsonObject();
            b.getAsJsonObject("needs").keySet().forEach(k -> wanted.add("dynasty.fitting." + k));
            b.getAsJsonObject("boons").keySet().forEach(k -> wanted.add("dynasty.boon." + k));
            b.getAsJsonObject("goods").keySet().forEach(k -> wanted.add("dynasty.good." + k));
        });
        holdings.getAsJsonObject("policies").keySet().forEach(k -> wanted.addAll(List.of("dynasty.policy." + k, "dynasty.policy." + k + ".text")));
        read(DATA + "matters.json").entrySet().forEach(m -> {
            String key = "dynasty.matter." + m.getKey();
            wanted.addAll(List.of(key, key + ".text"));
            m.getValue().getAsJsonObject().getAsJsonObject("choices").entrySet().forEach(c -> {
                String choice = key + "." + c.getKey();
                wanted.addAll(List.of(choice, choice + ".text"));
                c.getValue().getAsJsonObject().getAsJsonObject("outcomes").keySet().forEach(o -> wanted.add(choice + "." + o));
            });
        });
        JsonObject words = read("/assets/dynasty/lang/en_us.json");
        assertEquals(List.of(), wanted.stream().filter(k -> !words.has(k)).toList());
    }

    @Test
    void everyBuildingAndEffectHasAnEmblem() throws IOException {
        List<String> wanted = new ArrayList<>();
        read(DATA + "holdings.json").getAsJsonObject("buildings").entrySet().forEach(e -> {
            wanted.add(e.getKey());
            JsonObject b = e.getValue().getAsJsonObject();
            b.getAsJsonObject("boons").keySet().forEach(k -> wanted.add("boon_" + k));
            b.getAsJsonObject("goods").keySet().forEach(wanted::add);
        });
        assertEquals(List.of(), wanted.stream().filter(n -> HoldingTextTest.class.getResource("/assets/dynasty/textures/gui/sprites/emblem/" + n + ".png") == null).distinct().toList());
    }
}
