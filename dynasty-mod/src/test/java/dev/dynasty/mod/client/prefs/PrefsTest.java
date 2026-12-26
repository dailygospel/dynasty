package dev.dynasty.mod.client.prefs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrefsTest {
    @TempDir
    Path folder;

    @Test
    void whatWasSetIsStillSetNextTime() throws IOException {
        Path file = folder.resolve("config/dynasty.properties");
        assertEquals(Map.of(), Prefs.load(file));
        Map<Pref, Integer> set = new EnumMap<>(Map.of(Pref.SHAKE, 0, Pref.PACE, 90));
        Prefs.save(file, set);
        assertEquals(set, Prefs.load(file));
    }

    @Test
    void nonsenseCountsAsNeverSet() throws IOException {
        Path file = folder.resolve("dynasty.properties");
        Files.writeString(file, "shake=-5\npace=fast\nnews=200\nunheard_of=1\n");
        assertEquals(Map.of(Pref.NEWS, 200), Prefs.load(file));
        Files.writeString(file, "news=\\u12\n");
        assertEquals(Map.of(), Prefs.load(file));
    }

    @Test
    void everySettingStartsAsOneOfItsChoicesAndHasWords() throws IOException {
        JsonObject words;
        try (Reader in = new InputStreamReader(PrefsTest.class.getResourceAsStream("/assets/dynasty/lang/en_us.json"), StandardCharsets.UTF_8)) {
            words = JsonParser.parseReader(in).getAsJsonObject();
        }
        for (Pref p : Pref.values()) {
            assertTrue(p.choices().contains(p.normal()), p.key());
            assertTrue(words.has("dynasty.setting." + p.key()) && words.has("dynasty.setting." + p.key() + ".tip"), p.key());
        }
    }
}
