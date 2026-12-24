package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.Good;
import dev.dynasty.content.Terrain;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.economy.EconomySystem;
import dev.dynasty.strategy.holding.HoldingRules;
import dev.dynasty.strategy.holding.Stewardship;
import dev.dynasty.strategy.id.RegionId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Founding;
import dev.dynasty.strategy.realm.History;
import dev.dynasty.strategy.realm.Houses;
import dev.dynasty.strategy.realm.Names;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.WorldState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * Creates a campaign world: the land, its realms, their history, and an economy already in motion. A pure function of
 * settings and content; every stage draws from its own random stream, so changing one stage never reshuffles another.
 *
 * @param map the continent
 * @param state the world at dawn on day 0
 */
public record Genesis(ContinentMap map, WorldState state) {
    /** Years the economy runs before day 0, so prices and populations start settled rather than guessed. */
    private static final int SETTLING_YEARS = 3;

    /**
     * @param settings campaign settings
     * @param content content
     * @return the new world
     */
    public static Genesis create(CampaignSettings settings, GameContent content) {
        Draft d = new Draft(settings, content);
        LandmassStage.run(d);
        ClimateStage.run(d);
        RegionStage.run(d);
        HydrologyStage.run(d);
        SiteStage.run(d);
        RoadStage.run(d);

        WorldState state = new Founding(content, land(d), settings.kingdomCount(), d.streams.stream("realm/founding"))
                .found(-(long) settings.historyYears() * CampaignDate.DAYS_PER_YEAR);
        SplittableRandom nameRng = d.streams.stream("worldgen/names");
        Names names = new Houses(content, state).names();
        Culture[] regionCulture = regionCultures(d, state);
        List<Region> regions = regions(d, regionCulture, names, nameRng);

        new History(content, state, d.streams, d.roads, regions.stream().map(Region::name).toList(), settings.kingdomCount())
                .run();
        List<Settlement> ruined = state.settlements().values().stream().filter(Settlement::ruined).toList();
        List<PointOfInterest> pois = PoiStage.run(d, ruined.stream().map(s -> d.sites.get(s.id().value())).toList(),
                ruined.stream().map(Settlement::name).toList(), r -> names.place(regionCulture[r], nameRng));

        ContinentMap map = new ContinentMap(settings, grids(d), regions, d.rivers, d.sites, d.roads, pois);
        EconomySystem economy = new EconomySystem(content, map, d.streams, new Stewardship(content, map, d.streams, HoldingRules.loadBundled(content)));
        economy.seed(state);
        int chronicled = state.chronicle().size();
        WorldState settled = state.copy();
        for (long day = -(long) SETTLING_YEARS * CampaignDate.DAYS_PER_YEAR; day < 0; day++) {
            settled.setDay(day);
            economy.day(settled);
        }
        settled.setDay(0);
        // Shortages while the economy finds its feet are not history.
        settled.forgetAfter(chronicled);
        return new Genesis(map, settled);
    }

    private static Founding.Land land(Draft d) {
        return new Founding.Land() {
            @Override
            public List<SettlementSite> sites() {
                return d.sites;
            }

            @Override
            public List<Road> roads() {
                return d.roads;
            }

            @Override
            public double[] surroundings(SettlementSite site) {
                double[] out = new double[Terrain.values().length];
                int cx = d.grid.toCell(site.x());
                int cz = d.grid.toCell(site.z());
                int land = 0;
                for (int dz = -40; dz <= 40; dz += 2) {
                    for (int dx = -40; dx <= 40; dx += 2) {
                        if (dx * dx + dz * dz <= 1600 && d.grid.contains(cx + dx, cz + dz)) {
                            Terrain t = d.terrain[d.grid.index(cx + dx, cz + dz)];
                            if (!t.isWater()) {
                                out[t.ordinal()]++;
                                land++;
                            }
                        }
                    }
                }
                for (int i = 0; i < out.length; i++) {
                    out[i] /= Math.max(1, land);
                }
                return out;
            }
        };
    }

    /** Each region speaks the language of the settlement nearest its heart. */
    private static Culture[] regionCultures(Draft d, WorldState state) {
        Culture[] out = new Culture[d.regions.size()];
        for (int r = 0; r < out.length; r++) {
            int cell = d.regions.get(r).seedCell;
            int region = r;
            SettlementSite nearest = d.sites.stream().min(Comparator.comparingDouble((SettlementSite s) ->
                    (s.region().value() == region ? 0 : 1000)
                            + d.grid.distance(cell, d.grid.index(d.grid.toCell(s.x()), d.grid.toCell(s.z()))))
                    .thenComparing(SettlementSite::id)).orElseThrow();
            out[r] = d.content.culture(state.settlements().get(new SettlementId(nearest.id().value())).culture());
        }
        return out;
    }

    private static List<Region> regions(Draft d, Culture[] cultures, Names names, SplittableRandom rng) {
        List<Region> out = new ArrayList<>();
        for (int r = 0; r < d.regions.size(); r++) {
            Draft.RegionDraft q = d.regions.get(r);
            List<String> patterns = cultures[r].names().regionPatterns();
            String name = patterns.get(rng.nextInt(patterns.size())).replace("{place}", names.place(cultures[r], rng));
            List<DynastyId> resources = d.content.goods().stream()
                    .filter(g -> value(d, q, g) > 0)
                    .sorted(Comparator.comparingDouble((Good g) -> -value(d, q, g)).thenComparing(Good::id))
                    .limit(3).map(Good::id).toList();
            out.add(new Region(new RegionId(r), name, d.grid.toBlock(q.seedCell % d.grid.cells()),
                    d.grid.toBlock(q.seedCell / d.grid.cells()), q.cells, q.terrain, q.coastal, (int) Math.round(q.ley * 100),
                    resources, new java.util.TreeSet<>(q.neighbours.stream().map(RegionId::new).toList())));
        }
        return out;
    }

    private static double value(Draft d, Draft.RegionDraft r, Good g) {
        if (r.terrain.isWater()) {
            return 0;
        }
        return d.content.terrains().get(r.terrain).yield(g) * r.richness[g.index()] * g.basePrice();
    }

    private static ContinentMap.Grids grids(Draft d) {
        int n = d.grid.count();
        short[] height = new short[n];
        short[] water = new short[n];
        byte[] terrain = new byte[n];
        byte[] region = new byte[n];
        byte[] temperature = new byte[n];
        byte[] moisture = new byte[n];
        byte[] ley = new byte[n];
        IntStream.range(0, n).forEach(i -> {
            height[i] = (short) Math.round(d.height[i] * ContinentMap.HEIGHT_SCALE);
            water[i] = (short) Math.round(d.water[i] * ContinentMap.HEIGHT_SCALE);
            terrain[i] = (byte) d.terrain[i].ordinal();
            region[i] = (byte) (d.region[i] < 0 ? ContinentMap.NO_REGION : d.region[i]);
            temperature[i] = (byte) Math.round(d.temperature[i] * 255);
            moisture[i] = (byte) Math.round(d.moisture[i] * 255);
            ley[i] = (byte) Math.round(d.ley[i] * 255);
        });
        return new ContinentMap.Grids(height, water, terrain, region, temperature, moisture, ley);
    }
}
