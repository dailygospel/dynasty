package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Terrain;
import dev.dynasty.core.random.RandomStreams;
import java.util.ArrayList;
import java.util.List;

/** Mutable working state handed from one generator stage to the next. Never escapes this package. */
final class Draft {
    /** Sea surface height in blocks. */
    static final double SEA = 63;

    final CampaignSettings settings;
    final RandomStreams streams;
    final GameContent content;
    final MapGrid grid;
    /** Surface height in blocks. */
    final double[] height;
    /** Cells of the main landmass; only these hold regions, settlements and roads. */
    final boolean[] mainland;
    /** Distance to the coast in cells: positive on land, negative at sea. */
    final double[] coast;
    final double[] temperature;
    final double[] moisture;
    final double[] ley;
    final Terrain[] terrain;
    /** Region index per cell, -1 outside the mainland. */
    final int[] region;
    /** Upstream catchment in rain-weighted cells. */
    final double[] flow;
    final boolean[] river;
    /** Water surface height; 0 where there is none. */
    final double[] water;
    final List<RegionDraft> regions = new ArrayList<>();
    final List<River> rivers = new ArrayList<>();
    final List<SettlementSite> sites = new ArrayList<>();
    final List<Road> roads = new ArrayList<>();

    Draft(CampaignSettings settings, GameContent content) {
        this.settings = settings;
        this.content = content;
        this.streams = new RandomStreams(settings.seed());
        this.grid = MapGrid.of(settings);
        int n = grid.count();
        height = new double[n];
        mainland = new boolean[n];
        coast = new double[n];
        temperature = new double[n];
        moisture = new double[n];
        ley = new double[n];
        terrain = new Terrain[n];
        region = new int[n];
        flow = new double[n];
        river = new boolean[n];
        water = new double[n];
    }

    boolean isLand(int i) {
        return coast[i] > 0;
    }

    double slope(int i) {
        double max = 0;
        for (int d = 0; d < 8; d++) {
            int j = grid.neighbour(i, d);
            if (j >= 0) {
                max = Math.max(max, Math.abs(height[j] - height[i]) / MapGrid.step(d));
            }
        }
        return max;
    }

    /** Region under construction. */
    static final class RegionDraft {
        int seedCell;
        int cells;
        Terrain terrain;
        boolean coastal;
        double ley;
        /** Richness multiplier per good index. */
        double[] richness;
        final java.util.TreeSet<Integer> neighbours = new java.util.TreeSet<>();
    }
}
