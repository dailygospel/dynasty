package dev.dynasty.mod.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** That there are words for everything, and that translations fit. Also writes what translators need to {@code build/words}. */
class LanguageTest {
    private static final Pattern GAP = Pattern.compile("%(?:(\\d+)\\$)?s");
    /** Keys that stand in the code as a whole. One that ends in a dot is only the beginning of one. */
    private static final Pattern KEY = Pattern.compile("\"(dynasty\\.[a-z0-9_.]*[a-z0-9_])\"");
    /** Files and settings have names like that too. */
    private static final Set<String> OTHER = Set.of("dynasty.properties", "dynasty.mixins.json", "dynasty.tour", "dynasty.chapters", "dynasty.film");

    /** Something in the way that stands for this name in a sentence can be moved, but not left out or made up. */
    private static List<String> gaps(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = GAP.matcher(text.replace("%%", ""));
        while (m.find()) {
            out.add(m.group(1) == null ? Integer.toString(out.size() + 1) : m.group(1));
        }
        return out.stream().distinct().sorted().toList();
    }

    private static Map<String, String> all() {
        Map<String, String> all = new LinkedHashMap<>(Phrases.file());
        Phrases.told().forEach(all::putIfAbsent);
        return all;
    }

    @Test
    void writesDownEverythingThereIsToTranslate() throws IOException {
        Map<String, String> all = all();
        assertTrue(all.size() > 5000, "only " + all.size() + " texts");
        Path to = Path.of("build/words/en_us.json");
        Files.createDirectories(to.getParent());
        Files.writeString(to, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(all) + "\n");
    }

    @Test
    void whatIsWrittenTwiceSaysTheSame() {
        Map<String, String> file = Phrases.file();
        Set<String> wrong = new TreeSet<>();
        Phrases.told().forEach((k, v) -> {
            if (file.containsKey(k) && !gaps(file.get(k)).equals(gaps(v))) {
                wrong.add(k + ": " + file.get(k) + " / " + v);
            }
        });
        assertEquals(Set.of(), wrong);
    }

    @Test
    void theCodeAsksForNothingThatIsMissing() throws IOException {
        Map<String, String> all = all();
        Set<String> missing = new TreeSet<>();
        for (String root : List.of("src/main/java", "src/client/java")) {
            try (Stream<Path> files = Files.walk(Path.of(root))) {
                for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    Matcher m = KEY.matcher(Files.readString(p));
                    while (m.find()) {
                        String key = m.group(1);
                        if (!OTHER.contains(key) && !all.containsKey(key) && all.keySet().stream().noneMatch(k -> k.startsWith(key + "."))) {
                            missing.add(p.getFileName() + ": " + key);
                        }
                    }
                }
            }
        }
        assertEquals(Set.of(), missing);
    }

    @Test
    void translationsFit() throws IOException {
        Map<String, String> all = all();
        Set<String> wrong = new TreeSet<>();
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/assets/dynasty/lang"))) {
            for (Path p : files.filter(f -> f.toString().endsWith(".json") && !f.endsWith("en_us.json")).toList()) {
                JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                o.entrySet().forEach(e -> {
                    String english = all.get(e.getKey());
                    if (english == null) {
                        wrong.add(p.getFileName() + ": nothing is called " + e.getKey());
                    } else if (!gaps(english).equals(gaps(e.getValue().getAsString()))) {
                        wrong.add(p.getFileName() + ": " + e.getKey() + " has other gaps than the English");
                    }
                });
            }
        }
        assertEquals(Set.of(), wrong);
    }
}
