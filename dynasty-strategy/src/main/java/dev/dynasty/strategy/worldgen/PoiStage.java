package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.id.RegionId;
import dev.dynasty.strategy.worldgen.PointOfInterest.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.IntFunction;

/** Final stage: marks ruins left by history and scatters dungeons, lairs and shrines where they belong. */
final class PoiStage {
    private static final int SPACING = 13;

    private PoiStage() {
    }

    /**
     * @param ruins destroyed settlements
     * @param ruinNames names of {@code ruins}, in the same order
     * @param placeName draws a new place name fitting a region
     */
    static List<PointOfInterest> run(Draft d, List<SettlementSite> ruins, List<String> ruinNames, IntFunction<String> placeName) {
        SplittableRandom rng = d.streams.stream("worldgen/poi");
        List<PointOfInterest> out = new ArrayList<>();
        List<Integer> taken = new ArrayList<>();
        for (SettlementSite s : d.sites) {
            taken.add(d.grid.index(d.grid.toCell(s.x()), d.grid.toCell(s.z())));
        }
        for (int i = 0; i < ruins.size(); i++) {
            SettlementSite s = ruins.get(i);
            out.add(new PointOfInterest(Kind.RUIN, title(d, Kind.RUIN, ruinNames.get(i)), s.x(), s.z(), s.region()));
        }
        for (Kind kind : Kind.values()) {
            int count = kind == Kind.RUIN ? 0 : Math.max(2, (int) Math.round(count(kind) * d.regions.size() / 48.0));
            for (int n = 0; n < count; n++) {
                int best = -1;
                double bestScore = 0;
                for (int c = 0; c < 220; c++) {
                    int i = rng.nextInt(d.grid.count());
                    double score = fit(d, kind, i) * (0.6 + 0.4 * rng.nextDouble());
                    if (score > bestScore && taken.stream().allMatch(t -> d.grid.distance(t, i) >= SPACING)) {
                        bestScore = score;
                        best = i;
                    }
                }
                if (best >= 0) {
                    taken.add(best);
                    int region = d.region[best];
                    out.add(new PointOfInterest(kind, title(d, kind, placeName.apply(region)),
                            d.grid.toBlock(best % d.grid.cells()), d.grid.toBlock(best / d.grid.cells()), new RegionId(region)));
                }
            }
        }
        return out;
    }

    private static String title(Draft d, Kind kind, String name) {
        return d.content.text().get("poi." + kind.name().toLowerCase(java.util.Locale.ROOT)).replace("{0}", name);
    }

    private static int count(Kind kind) {
        return switch (kind) {
            case RUIN -> 0;
            case IMPERIAL_VAULT -> 5;
            case BARROW -> 6;
            case BANDIT_HIDEOUT -> 9;
            case BLIGHTED_MINE -> 3;
            case LEY_WELL -> 5;
            case MONSTER_LAIR -> 7;
            case HERMIT_SHRINE -> 4;
        };
    }

    /** How well a cell suits a kind of place; 0 rules it out. */
    private static double fit(Draft d, Kind kind, int i) {
        Terrain t = d.terrain[i];
        if (!d.mainland[i] || t.isWater() || d.river[i] || d.coast[i] < 2.5 || d.slope(i) > 22) {
            return 0;
        }
        boolean wild = t != Terrain.HEARTLAND && t != Terrain.COAST;
        return switch (kind) {
            case RUIN -> 0;
            case IMPERIAL_VAULT -> 0.4 + d.ley[i];
            case BARROW -> t == Terrain.HIGHLAND || t == Terrain.TUNDRA ? 1 : t == Terrain.HEARTLAND || t == Terrain.STEPPE ? 0.6 : 0.1;
            case BANDIT_HIDEOUT -> t == Terrain.TEMPERATE_FOREST || t == Terrain.HIGHLAND ? 1 : wild ? 0.7 : 0.15;
            case BLIGHTED_MINE -> t == Terrain.BLIGHTED ? 1 : 0;
            case LEY_WELL -> d.ley[i] > 0.45 ? d.ley[i] : 0;
            case MONSTER_LAIR -> t == Terrain.MOUNTAIN || t == Terrain.MARSH || t == Terrain.BLIGHTED ? 1 : wild ? 0.6 : 0;
            case HERMIT_SHRINE -> wild ? 0.8 : 0.1;
        };
    }
}
