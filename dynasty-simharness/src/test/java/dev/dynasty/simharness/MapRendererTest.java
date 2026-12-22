package dev.dynasty.simharness;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.GameContent;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Difficulty;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapRendererTest {
    @TempDir
    Path dir;

    @Test
    void writesMapAndChronicle() throws Exception {
        SimHarness.run(new CampaignSettings(4, 4096, 4, 20, Difficulty.STANDARD), GameContent.loadBundled(), 0, dir);
        assertTrue(Files.size(dir.resolve("seed-4.png")) > 100_000);
        assertTrue(Files.readString(dir.resolve("seed-4-chronicle.txt")).contains("founds the"));
    }
}
