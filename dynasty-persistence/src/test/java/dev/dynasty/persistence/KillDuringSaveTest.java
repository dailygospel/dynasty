package dev.dynasty.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Kills a JVM that is saving in a tight loop at random moments, then checks the store always loads a
 * consistent generation (all sections from the same save). Required by ROADMAP M4 acceptance criteria.
 */
class KillDuringSaveTest {
    static final int ITERATIONS = 20;

    @TempDir
    Path tmp;

    @Test
    void storeSurvivesProcessKills() throws Exception {
        Random rnd = new Random(20261220L);
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = System.getProperty("java.class.path");
        long lastGen = 0;
        int recovered = 0;
        for (int i = 0; i < ITERATIONS; i++) {
            Process p = new ProcessBuilder(java, "-cp", cp, SaveLoopMain.class.getName(), tmp.toString())
                    .redirectErrorStream(true).start();
            try (var r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null && !line.contains("READY")) {
                    // Child output before READY is ignored (JVM banners etc.).
                }
                Thread.sleep(rnd.nextInt(20, 300));
                p.destroyForcibly();
                assertTrue(p.waitFor(30, TimeUnit.SECONDS), "child did not die");
            }

            LoadResult res = new CampaignStore(tmp, 3).load();
            Set<Integer> counters = new HashSet<>();
            res.sections().values().forEach(s -> counters.add(s.data().getAsJsonObject().get("counter").getAsInt()));
            assertEquals(1, counters.size(), "sections from different saves mixed: " + counters);
            assertEquals(5, res.sections().size());
            assertTrue(res.generation() >= lastGen, "generation went backwards");
            lastGen = res.generation();
            if (res.recovered()) {
                recovered++;
            }
        }
        System.out.println("Kill test: " + ITERATIONS + " kills, final generation " + lastGen + ", recoveries " + recovered);
    }
}
