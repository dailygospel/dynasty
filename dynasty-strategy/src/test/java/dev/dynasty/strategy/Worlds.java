package dev.dynasty.strategy;

import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Difficulty;

/** Shared test worlds. */
public final class Worlds {
    /** Shipped content. */
    public static final GameContent CONTENT = GameContent.loadBundled();

    private Worlds() {
    }

    /**
     * @param seed seed
     * @return the smallest legal campaign, with a shorter history, for fast tests
     */
    public static CampaignSettings small(long seed) {
        return new CampaignSettings(seed, CampaignSettings.MIN_SIZE, 4, 40, Difficulty.STANDARD);
    }

    /**
     * @param settings settings
     * @return a new simulation
     */
    public static Simulation create(CampaignSettings settings) {
        return Simulation.create(settings, CONTENT, new SimpleEventBus());
    }
}
