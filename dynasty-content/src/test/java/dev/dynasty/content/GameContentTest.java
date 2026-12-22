package dev.dynasty.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GameContentTest {
    @Test
    void bundledContentIsValidAndIndexed() {
        GameContent c = GameContent.loadBundled();
        assertEquals(30, c.goods().size());
        assertEquals(6, c.cultures().size());
        for (int i = 0; i < c.goods().size(); i++) {
            assertEquals(i, c.goods().get(i).index());
        }
    }

    @Test
    void reportsEveryProblemAtOnce() {
        List<String> problems = problemsWith(Map.of(
                "recipes/workshops.json", "{\"bad\":{\"output\":\"nope\",\"labour\":1,\"inputs\":{\"missing\":1}}}",
                "cultures/ostrane.json", "{ not json"));
        assertTrue(problems.stream().anyMatch(p -> p.contains("unknown good 'nope'")), problems::toString);
        assertTrue(problems.stream().anyMatch(p -> p.contains("unknown good 'missing'")), problems::toString);
        assertTrue(problems.stream().anyMatch(p -> p.startsWith("cultures/ostrane.json")), problems::toString);
        // With no recipes left, workshop goods can no longer be obtained.
        assertTrue(problems.stream().anyMatch(p -> p.contains("'tools' can be neither")), problems::toString);
    }

    private static List<String> problemsWith(Map<String, String> overrides) {
        ContentLoader loader = new ContentLoader(p -> overrides.containsKey(p) ? overrides.get(p) : ContentLoader.readBundled(p));
        return assertThrows(ContentException.class, loader::load).problems();
    }
}
