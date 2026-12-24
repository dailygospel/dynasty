package dev.dynasty.simharness;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.GameContent;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The M1 acceptance run: 50 default campaigns, a century each. */
@Tag("soak")
class SoakTest {
    @Test
    void fiftySeedsForAHundredYears() {
        GameContent content = GameContent.loadBundled();
        List<SimHarness.Result> all = LongStream.rangeClosed(1, 50).parallel()
                .mapToObj(s -> SimHarness.run(CampaignSettings.standard(s), content, 100, null)).toList();
        System.out.println(Report.summary(all));
        assertAll(all.stream().map(r -> () -> check(r)));
    }

    private static void check(SimHarness.Result r) {
        String seed = "seed " + r.seed() + ": ";
        assertEquals(List.of(), r.violations(), seed);
        assertTrue(r.generateMillis() < 30_000, seed + "generation took " + r.generateMillis() + " ms");
        assertTrue(r.tickMicros() < 2_000, seed + "strategic tick took " + r.tickMicros() + " us");
        range(r, "population_growth", 0.7, 2.5);
        range(r, "hunger", 0, 0.05);
        range(r, "price.grain", 0.5, 3);
        range(r, "town.population", 2500, 4000);
        // Averages hide a dead town, so check the worst one too.
        range(r, "smallest_town", 1500, 4000);
        range(r, "town.garrison", 25, 80);
        range(r, "largest_realm_share", 0.1, 0.55);
        // A realm may have its great days, but none swallows the continent.
        range(r, "peak_realm_share", 0.15, 0.55);
        range(r, "live.holding_taken", 20, 900);
        range(r, "kingdoms", 5, 7);
        range(r, "nobles", 60, 500);
    }

    private static void range(SimHarness.Result r, String metric, double min, double max) {
        double v = r.metrics().get(metric);
        assertTrue(v >= min && v <= max, "seed " + r.seed() + ": " + metric + " = " + v + ", expected " + min + ".." + max);
    }
}
