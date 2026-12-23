package dev.dynasty.terrain;

import dev.dynasty.content.GameContent;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Difficulty;
import dev.dynasty.strategy.worldgen.Genesis;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Worlds shared between tests; building one takes seconds. */
final class Worlds {
    private static final GameContent CONTENT = GameContent.loadBundled();
    private static final Map<Long, LandModel> LANDS = new ConcurrentHashMap<>();

    private Worlds() {
    }

    static LandModel land(long seed) {
        return LANDS.computeIfAbsent(seed, Worlds::build);
    }

    static LandModel build(long seed) {
        return build(seed, LandModel.LAYOUT);
    }

    static LandModel build(long seed, int layout) {
        Genesis g = Genesis.create(new CampaignSettings(seed, 8192, 6, 20, Difficulty.STANDARD), CONTENT);
        return new LandModel(g.map(), g.state(), Blueprints.load("ostrane"), layout);
    }
}
