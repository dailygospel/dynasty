package dev.dynasty.mod.saga;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Whatever people may say about the world is written down, and whatever is written down is said by somebody. */
class GossipTest {
    private static final Pattern WAY = Pattern.compile("dynasty\\.gossip\\.(.+)\\.(\\d+)");

    @Test
    void everyWayOfSayingSomethingIsWritten() throws IOException {
        JsonObject words;
        try (Reader in = new InputStreamReader(GossipTest.class.getResourceAsStream("/assets/dynasty/lang/en_us.json"), StandardCharsets.UTF_8)) {
            words = JsonParser.parseReader(in).getAsJsonObject();
        }
        Map<String, Integer> written = new TreeMap<>();
        Map<String, Integer> highest = new TreeMap<>();
        for (String key : words.keySet()) {
            Matcher m = WAY.matcher(key);
            if (m.matches()) {
                written.merge(m.group(1), 1, Integer::sum);
                highest.merge(m.group(1), Integer.parseInt(m.group(2)), Math::max);
            }
        }
        assertEquals(new TreeMap<>(Gossip.WAYS), written);
        assertEquals(written, highest);
    }
}
