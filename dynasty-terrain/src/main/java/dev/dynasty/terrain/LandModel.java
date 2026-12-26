package dev.dynasty.terrain;

import dev.dynasty.content.Terrain;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Noise;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The whole continent at block resolution, computed on demand. Immutable once built and safe to read from any thread, so
 * chunks can be generated in parallel and in any order with the same result.
 */
public final class LandModel {
    /** Sea surface plane: the top water block is one below. */
    public static final int SEA_LEVEL = Waterways.SEA;
    private static final int EDGE = 18;
    private static final double SHOULDER = 1.2;

    /**
     * Edition of the settlement plans for new campaigns. A world that is half built must go on by the plans it was begun
     * with, so campaigns remember theirs. 1: up to M5; 2: every town house has a street in front of its door; 3: no two
     * towns or castles are laid out alike, and each is built of its own materials. Lamps along every street came to the
     * third edition later; each stands on a column of its own, so half-built worlds can take them in. 4: towns and castles
     * differ in size and kind. 5: castles are strongholds that rise above any town, see {@link StrongholdPlanner}.
     */
    public static final int LAYOUT = 5;
    /** How far a stronghold is raised above the land around it. */
    private static final int MOUND = 9;

    private final ContinentMap map;
    private final Relief relief;
    private final Waterways water;
    private final RoadNetwork roads;
    private final List<SiteFrame> frames;
    private final List<SitePlan> plans;
    private final int[][] siteIndex;
    private final int siteHalf;
    /** Whether the land forgets about a road gradually. Before the fifth edition it did so at the edge of some chunk. */
    private final boolean eased;
    private final Noise shore;
    private final Homeland homeland;
    private final Vault vault;
    private final List<Delve> delves;

    /**
     * Prepares a continent. Takes a second or two.
     *
     * @param map continent
     * @param state realms, for the culture and fate of each settlement
     * @param kit blueprints to build with
     */
    public LandModel(ContinentMap map, StateView state, Blueprints kit) {
        this(map, state, kit, LAYOUT);
    }

    /**
     * Prepares a continent by the plans of an earlier edition.
     *
     * @param map continent
     * @param state realms, for the culture and fate of each settlement
     * @param kit blueprints to build with
     * @param layout edition the campaign was begun with, see {@link #LAYOUT}
     */
    public LandModel(ContinentMap map, StateView state, Blueprints kit, int layout) {
        this.map = map;
        eased = layout >= 5;
        relief = new Relief(map);
        water = new Waterways(map);
        RandomStreams streams = new RandomStreams(map.settings().seed());
        shore = new Noise(streams.stream("terrain/shore"));
        double[][] pull = new double[map.sites().size()][2];
        for (Road r : map.roads()) {
            pull(map, r, r.from().value(), Math.min(8, r.points().size() - 1), pull);
            pull(map, r, r.to().value(), Math.max(0, r.points().size() - 9), pull);
        }
        frames = new ArrayList<>();
        for (SettlementSite s : map.sites()) {
            Settlement life = state.settlements().get(s.id());
            int i = s.id().value();
            frames.add(SiteFrame.of(new SettlementInfo(s, life.name(), life.culture(), life.ruined()), pull[i][0], pull[i][1]));
        }
        if (layout >= 3) {
            draw(kit, streams, layout);
        }
        siteHalf = map.settings().size() / 32 + 8;
        siteIndex = indexSites();
        roads = new RoadNetwork(map, frames, relief, water, layout);
        List<SettlementInfo> settlements = frames.stream().map(SiteFrame::info).toList();
        homeland = Homeland.pick(map, settlements);
        vault = Vault.find(settlements.get(homeland.home().value()), settlements, Blueprints.load("imperium"), this::wild);
        SitePlanner.Lie lie = new SitePlanner.Lie() {
            @Override
            public int ground(int x, int z) {
                return bare(x, z).ground[Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16)];
            }

            @Override
            public boolean open(int x, int z) {
                LandChunk c = bare(x, z);
                int i = Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16);
                return c.water[i] == LandChunk.DRY && c.cover[i] == 0;
            }

            @Override
            public boolean fertile(int x, int z) {
                return switch (relief.terrainAt(x, z)) {
                    case HEARTLAND, TEMPERATE_FOREST, STEPPE, COAST, ENCHANTED_WOODS, MARSH -> true;
                    default -> false;
                };
            }
        };
        SitePlan[] out = new SitePlan[frames.size()];
        IntStream.range(0, out.length).parallel().forEach(i -> out[i] = SitePlanner.plan(frames.get(i), kit, roads, lie, streams, layout));
        plans = List.of(out);
        delves = Delves.dig(map, settlements.get(homeland.home().value()), plans, vault, streams, new Delves.Lie() {
            @Override
            public double fit(int x, int z) {
                return wild(x, z);
            }

            @Override
            public int ground(int x, int z) {
                return bare(x, z).ground[Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16)];
            }
        });
        bareCache.remove();
    }

    /** Draws up every walled place and gives each settlement its materials. Neighbours of a kind take care to differ. */
    private void draw(Blueprints kit, RandomStreams streams, int layout) {
        java.util.Map<String, List<Looks.Palette>> used = new java.util.HashMap<>();
        int first = streams.stream("terrain/schemes").nextInt(TownPlanner.Scheme.values().length);
        int[] rank = new int[frames.size()];
        int towns = 0;
        for (int i = 0; i < rank.length; i++) {
            SettlementInfo info = frames.get(i).info();
            List<Looks.Palette> others = used.computeIfAbsent(info.site().type() + " " + info.culture(), k -> new ArrayList<>());
            Looks.Palette p = Looks.bundled().palette(info.culture().path(), streams.stream("terrain/look", i), others);
            others.add(p);
            SiteFrame f = frames.get(i);
            frames.set(i, (layout >= 5 && info.site().type() == SettlementType.CASTLE ? f.raised(MOUND) : f).with(p, null));
            rank[i] = info.site().type() == SettlementType.TOWN ? towns++ : -1;
        }
        CityPlanner.Plan[] towns4 = new CityPlanner.Plan[rank.length];
        FortPlanner.Plan[] forts = new FortPlanner.Plan[rank.length];
        StrongholdPlanner.Plan[] strongholds = new StrongholdPlanner.Plan[rank.length];
        if (layout >= 5) {
            vary(SettlementType.CASTLE, strongholds, StrongholdPlanner.Plan::any, StrongholdPlanner.Plan::like, -1, p -> true, streams.stream("terrain/strongholds"));
        }
        if (layout >= 4) {
            vary(SettlementType.TOWN, towns4, CityPlanner.Plan::any, CityPlanner.Plan::like,
                    // The town where a campaign begins has work for everybody in the story.
                    Homeland.pick(map, frames.stream().map(SiteFrame::info).toList()).town().value(), p -> p.size() != CityPlanner.Size.SMALL, streams.stream("terrain/towns"));
            vary(SettlementType.CASTLE, forts, FortPlanner.Plan::any, FortPlanner.Plan::like, -1, p -> true, streams.stream("terrain/castles"));
        }
        SiteFrame[] out = new SiteFrame[rank.length];
        IntStream.range(0, rank.length).parallel().forEach(i -> {
            SiteFrame f = frames.get(i);
            int gate = Integer.numberOfTrailingZeros(f.gates());
            GroundPlan plan = switch (f.info().site().type()) {
                case TOWN -> layout >= 4 ? CityPlanner.draw(towns4[i], kit, streams.stream("terrain/town", i), f.palette()) : TownPlanner.draw(rank[i], first, kit, streams.stream("terrain/town", i), f.palette());
                case CASTLE -> layout >= 5 ? StrongholdPlanner.draw(strongholds[i], gate, kit, streams.stream("terrain/stronghold", i), f.palette())
                        : layout == 4 ? FortPlanner.draw(forts[i], gate, kit, streams.stream("terrain/castle", i), f.palette())
                        : CastlePlanner.draw(gate, kit, streams.stream("terrain/castle", i), f.palette());
                case VILLAGE -> null;
            };
            out[i] = f.with(f.palette(), plan);
        });
        frames.clear();
        frames.addAll(List.of(out));
    }

    /** Hands out plans so that the closer two places of a kind lie, the less they have in common. */
    private <T> void vary(SettlementType type, T[] out, java.util.function.Function<java.util.SplittableRandom, T> any,
                          java.util.function.ToDoubleBiFunction<T, T> like, int home, java.util.function.Predicate<T> fit, java.util.SplittableRandom rng) {
        for (int i = 0; i < out.length; i++) {
            SettlementSite s = frames.get(i).info().site();
            if (s.type() != type) {
                continue;
            }
            double least = Double.MAX_VALUE;
            for (int k = 0; k < 60; k++) {
                T plan = any.apply(rng);
                if (i == home && !fit.test(plan)) {
                    continue;
                }
                double sum = 0;
                for (int j = 0; j < i; j++) {
                    if (out[j] != null) {
                        SettlementSite o = frames.get(j).info().site();
                        double d = 200 + Math.hypot(s.x() - o.x(), s.z() - o.z());
                        sum += like.applyAsDouble(plan, out[j]) / (d * d);
                    }
                }
                if (sum < least) {
                    least = sum;
                    out[i] = plan;
                }
            }
        }
    }

    /** Surface plane of wild ground; negative where there is water or a road close by. */
    private double wild(int x, int z) {
        double h = relief.at(x, z);
        int cx = Math.floorDiv(x, 16);
        int cz = Math.floorDiv(z, 16);
        boolean unfit = water.lakeAt(x, z) > 0.02 || relief.broadHeight(x, z) < SEA_LEVEL || water.index.near(cx, cz).length > 0
                || relief.terrainAt(x, z) == Terrain.MARSH;
        for (int r : roads.index.near(cx, cz)) {
            unfit |= Math.hypot(roads.x[r] - x, roads.z[r] - z) < 24;
        }
        return unfit ? -h : h;
    }

    private static void pull(ContinentMap map, Road r, int site, int point, double[][] pull) {
        SettlementSite s = map.sites().get(site);
        double dx = r.points().get(point).x() - s.x();
        double dz = r.points().get(point).z() - s.z();
        double d = Math.max(1, Math.hypot(dx, dz));
        pull[site][0] += dx / d;
        pull[site][1] += dz / d;
    }

    private int[][] indexSites() {
        int w = siteHalf * 2;
        List<List<Integer>> lists = new ArrayList<>();
        for (int i = 0; i < w * w; i++) {
            lists.add(null);
        }
        for (SiteFrame f : frames) {
            int r = f.plateau() + SiteFrame.FALLOFF + 24;
            for (int cz = Math.floorDiv(f.z() - r, 16); cz <= Math.floorDiv(f.z() + r, 16); cz++) {
                for (int cx = Math.floorDiv(f.x() - r, 16); cx <= Math.floorDiv(f.x() + r, 16); cx++) {
                    int i = (cz + siteHalf) * w + cx + siteHalf;
                    if (lists.get(i) == null) {
                        lists.set(i, new ArrayList<>());
                    }
                    lists.get(i).add(f.info().site().id().value());
                }
            }
        }
        int[][] out = new int[w * w][];
        for (int i = 0; i < out.length; i++) {
            out[i] = lists.get(i) == null ? null : lists.get(i).stream().mapToInt(Integer::intValue).toArray();
        }
        return out;
    }

    private int[] sitesNear(int cx, int cz) {
        int x = cx + siteHalf;
        int z = cz + siteHalf;
        int w = siteHalf * 2;
        int[] s = x < 0 || z < 0 || x >= w || z >= w ? null : siteIndex[z * w + x];
        return s == null ? new int[0] : s;
    }

    /** @return the continent this land realises */
    public ContinentMap map() {
        return map;
    }

    /** @return settlement layouts, position = settlement id */
    public List<SitePlan> plans() {
        return plans;
    }

    /** @return where the wanderer's story begins */
    public Homeland homeland() {
        return homeland;
    }

    /** @return the vault near the home village */
    public Vault vault() {
        return vault;
    }

    /** @return what lies under the land elsewhere, in the order of the map's places of interest */
    public List<Delve> delves() {
        return delves;
    }

    /**
     * @param place position among the map's places of interest
     * @return what lies under it; empty if nothing does
     */
    public java.util.Optional<Delve> delve(int place) {
        return delves.stream().filter(d -> d.place() == place).findFirst();
    }

    /**
     * @param x block x
     * @param y block y
     * @param z block z
     * @return the place under the land that a block belongs to, its door not included; null if to none
     */
    public Delve delveAt(int x, int y, int z) {
        for (Delve d : delves) {
            if (y < d.y() && Math.abs(d.x() - x) < 400 && Math.abs(d.z() - z) < 400 && d.at(x, y, z) != null) {
                return d;
            }
        }
        return null;
    }

    /**
     * Pieces that reach into a chunk.
     *
     * @param chunkX chunk x
     * @param chunkZ chunk z
     * @return pieces with their settlement's plan
     */
    public List<Placed> piecesIn(int chunkX, int chunkZ) {
        List<Placed> out = new ArrayList<>();
        int x0 = chunkX * 16;
        int z0 = chunkZ * 16;
        for (int s : sitesNear(chunkX, chunkZ)) {
            for (SitePlan.Piece p : plans.get(s).pieces()) {
                if (reaches(p, x0, z0)) {
                    out.add(new Placed(p, plans.get(s).info().ruined(), true));
                }
            }
            for (SitePlan.Piece p : plans.get(s).below()) {
                if (reaches(p, x0, z0)) {
                    out.add(new Placed(p, false, false));
                }
            }
        }
        for (SitePlan.Piece p : vault.pieces()) {
            if (reaches(p, x0, z0)) {
                out.add(new Placed(p, false, false));
            }
        }
        out.addAll(delvesIn(chunkX, chunkZ));
        return out;
    }

    /**
     * What of the places under the land reaches into a chunk.
     *
     * @param chunkX chunk x
     * @param chunkZ chunk z
     * @return pieces in the order in which they are built
     */
    public List<Placed> delvesIn(int chunkX, int chunkZ) {
        List<Placed> out = new ArrayList<>();
        for (Delve d : delves) {
            if (Math.abs(d.x() - chunkX * 16) < 400 && Math.abs(d.z() - chunkZ * 16) < 400) {
                for (SitePlan.Piece p : d.pieces()) {
                    if (reaches(p, chunkX * 16, chunkZ * 16)) {
                        out.add(new Placed(p, false, false));
                    }
                }
            }
        }
        return out;
    }

    private static boolean reaches(SitePlan.Piece p, int x0, int z0) {
        return p.x() <= x0 + 15 && p.maxX() >= x0 && p.z() <= z0 + 15 && p.maxZ() >= z0;
    }

    /**
     * A piece to be built.
     *
     * @param piece piece
     * @param ruined whether time or war has been at it
     * @param founded whether its plot is levelled first; what lies underground needs none
     */
    public record Placed(SitePlan.Piece piece, boolean ruined, boolean founded) {
    }

    /**
     * Terrain type with natural-looking borders.
     *
     * @param x block x
     * @param z block z
     * @return terrain
     */
    public Terrain terrainAt(int x, int z) {
        return relief.terrainAt(x, z);
    }

    /**
     * Generates the surface of one chunk.
     *
     * @param chunkX chunk x
     * @param chunkZ chunk z
     * @return the surface
     */
    public LandChunk chunk(int chunkX, int chunkZ) {
        return compute(chunkX, chunkZ, true);
    }

    /**
     * One column by itself, much cheaper than the chunk around it.
     *
     * @param x block x
     * @param z block z
     * @return height of the ground, 1 if it is under water, and 1 if there is a road
     */
    int[] lie(int x, int z) {
        int cx = Math.floorDiv(x, 16);
        int cz = Math.floorDiv(z, 16);
        double[] ground = new double[1];
        int[] level = {LandChunk.DRY};
        int[] road = new int[1];
        column(x, z, 0, water.index.near(cx, cz), roads.index.near(cx, cz), sitesNear(cx, cz), ground, level, road, new double[1], new boolean[1], true);
        return new int[] {(int) Math.floor(ground[0]), level[0] == LandChunk.DRY || road[0] >= 0 ? 0 : 1, road[0] >= 0 ? 1 : 0};
    }

    /** Length of the way by road between two settlements, in blocks. */
    double byRoad(int from, int to) {
        return roads.length(from, to);
    }

    /** The piece of road nearest to a place; null if there is none in all the land. */
    double[] nearestRoad(int x, int z) {
        int best = -1;
        double found = Double.MAX_VALUE;
        for (int i = 0; i < roads.x.length; i++) {
            double d = Math.hypot(roads.x[i] - x, roads.z[i] - z);
            if (d < found) {
                found = d;
                best = i;
            }
        }
        return best < 0 ? null : new double[] {roads.x[best], roads.z[best]};
    }

    private final ThreadLocal<java.util.HashMap<Long, LandChunk>> bareCache = ThreadLocal.withInitial(java.util.HashMap::new);

    /** Land without settlement layouts, which is what layouts are planned on. */
    private LandChunk bare(int x, int z) {
        int cx = Math.floorDiv(x, 16);
        int cz = Math.floorDiv(z, 16);
        java.util.HashMap<Long, LandChunk> cache = bareCache.get();
        if (cache.size() > 600) {
            cache.clear();
        }
        return cache.computeIfAbsent((long) cx << 32 | cz & 0xffffffffL, k -> compute(cx, cz, false));
    }

    private LandChunk compute(int chunkX, int chunkZ, boolean settled) {
        int[] rivers = water.index.near(chunkX, chunkZ);
        int[] ways = roads.index.near(chunkX, chunkZ);
        int[] sites = sitesNear(chunkX, chunkZ);
        int n = EDGE * EDGE;
        double[] ground = new double[n];
        int[] level = new int[n];
        int[] road = new int[n];
        double[] roadDist = new double[n];
        boolean[] river = new boolean[n];
        int[] floorAt = new int[n];
        int x0 = chunkX * 16 - 1;
        int z0 = chunkZ * 16 - 1;
        Arrays.fill(level, LandChunk.DRY);
        for (int i = 0; i < n; i++) {
            column(x0 + i % EDGE, z0 + i / EDGE, i, rivers, ways, sites, ground, level, road, roadDist, river, settled);
        }
        for (int i = 0; i < n; i++) {
            floorAt[i] = (int) Math.floor(ground[i] + (road[i] >= 0 ? 1e-9 : 0.5));
        }
        LandChunk out = new LandChunk();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = (z + 1) * EDGE + x + 1;
                int o = z * 16 + x;
                finish(out, o, i, x0 + x + 1, z0 + z + 1, ground, level, road, roadDist, river, floorAt, sites, settled);
            }
        }
        return out;
    }

    private void column(int x, int z, int i, int[] rivers, int[] ways, int[] sites, double[] ground, int[] level, int[] road,
                        double[] roadDist, boolean[] river, boolean settled) {
        double h = relief.at(x, z);
        double base = relief.broadHeight(x, z);

        // Settlement plateau.
        for (int s : sites) {
            SiteFrame f = frames.get(s);
            double d = Math.hypot(x - f.x(), z - f.z());
            // The edge wanders outwards so the level ground never reads as a disc.
            d -= 9 * Math.min(1, d / f.plateau()) * (1 + shore.fbm(x / 47.0 + 20, z / 47.0, 2));
            double fall = Math.max(SiteFrame.FALLOFF, 1.9 * Math.abs(h - f.groundY()));
            fall = Math.min(fall, SiteFrame.FALLOFF + 20);
            if (d < f.plateau() + fall) {
                double w = 1 - Noise.smooth(f.plateau(), f.plateau() + fall, d);
                h = Noise.lerp(w, h, f.groundY());
            }
        }

        if (settled) {
            double d = Math.hypot(x - vault.x(), z - vault.z());
            if (d < Vault.PLATEAU + Vault.FALLOFF) {
                h = Noise.lerp(1 - Noise.smooth(Vault.PLATEAU, Vault.PLATEAU + Vault.FALLOFF, d), h, vault.y());
            }
            for (Delve v : delves) {
                double e = Math.abs(x - v.x()) > 40 ? 40 : Math.hypot(x - v.x(), z - v.z());
                if (e < Delve.PLATEAU + Delve.FALLOFF) {
                    h = Noise.lerp(1 - Noise.smooth(Delve.PLATEAU, Delve.PLATEAU + Delve.FALLOFF, e), h, v.y());
                }
            }
        }

        // Lakes: water inside the outline, and a shore that always holds it.
        double lake = water.lakeAt(x, z);
        if (lake > 0.02) {
            double m = lake + 0.10 * shore.fbm(x / 19.0, z / 19.0, 2);
            int l = water.lakeLevelAt(x, z);
            if (m > 0.5) {
                level[i] = l;
                h = Math.min(h, l - 1 - 11 * (m - 0.5));
            } else {
                h = Math.max(h, l + 1.0 - 14 * Math.max(0, 0.36 - m));
            }
        }

        // Rivers.
        double edge = Double.MAX_VALUE;
        int nearest = -1;
        double wobble = 1.4 * shore.fbm(x / 11.0 + 70, z / 11.0, 2);
        for (int r : rivers) {
            double dx = water.x[r] - x;
            double dz = water.z[r] - z;
            double d = Math.sqrt(dx * dx + dz * dz) - water.half[r];
            if (d < edge) {
                edge = d;
                nearest = r;
            }
        }
        if (nearest >= 0 && level[i] == LandChunk.DRY) {
            double half = water.half[nearest];
            int l = water.level[nearest];
            double d = edge + Math.clamp(wobble, -1.0, 1.0) * Math.min(1, half / 4);
            if (d < 0) {
                double deep = 1.2 + Math.min(4.5, half * 0.42);
                double t = Math.min(1, -d / Math.max(1.5, half * 0.75));
                h = Math.min(h, l - 1 - (deep - 1) * t * (2 - t));
                level[i] = l;
                river[i] = true;
            } else if (d < 14) {
                double bank = Noise.smooth(0, 5 + half * 0.6, d);
                h = Noise.lerp(bank, Math.min(l + 1.2, Math.max(h, l + 0.6)), h);
                h = Math.max(h, l + 0.6 - 3.0 * Noise.smooth(3, 14, d) * 4);
            }
        }
        if (level[i] == LandChunk.DRY && base < SEA_LEVEL) {
            level[i] = SEA_LEVEL;
            h = Math.min(h, SEA_LEVEL - 1);
        }

        // Roads cut into slopes and stand on embankments.
        double close = Double.MAX_VALUE;
        int on = -1;
        for (int r : ways) {
            double dx = roads.x[r] - x;
            double dz = roads.z[r] - z;
            double d = Math.sqrt(dx * dx + dz * dz) - RoadNetwork.halfWidth(roads.kind[r]);
            if (d < close) {
                close = d;
                on = r;
            }
        }
        road[i] = -1;
        if (on >= 0) {
            double[] hit = project(on, x, z);
            double y = hit[0];
            close = hit[1] - RoadNetwork.halfWidth(roads.kind[on]);
            if (level[i] == LandChunk.DRY) {
                if (close <= 0) {
                    h = y;
                } else {
                    double off = Math.max(0, close - SHOULDER);
                    if (eased) {
                        // Lets go of the land before the road is out of reach, or there would be a step where it is.
                        off += 0.6 * Math.max(0, off - 12) * Math.max(0, off - 12);
                    }
                    h = Math.clamp(h, y - 0.75 * off, y + 0.9 * off + 0.4);
                }
            }
            if (close <= 0 || level[i] != LandChunk.DRY && close <= 1.0) {
                road[i] = on;
            }
        }
        roadDist[i] = close;
        ground[i] = level[i] == LandChunk.DRY && close > 5 && sites.length == 0 ? pool(x, z, h, base, i, level) : h;
    }

    /** Standing water in marshes. Only where the land is level enough that a pool cannot spill into its neighbour. */
    private double pool(int x, int z, double h, double base, int i, int[] level) {
        double wet = shore.fbm(x / 26.0 - 50, z / 26.0, 3);
        double part = base - Math.floor(base);
        double even = Math.min(Noise.smooth(0.04, 0.2, part), 1 - Noise.smooth(0.8, 0.96, part));
        if (wet * even < 0.05 || relief.terrainAt(x, z) != Terrain.MARSH) {
            return h;
        }
        level[i] = (int) Math.floor(base);
        return level[i] - 1 - 2.2 * Math.min(1, 4 * (wet * even - 0.05));
    }

    /**
     * Drops a column onto the road at a sample: height of the surface there and distance from the centre line. Working
     * with the links rather than the bare samples keeps the edges straight and the grade free of steps.
     */
    private double[] project(int sample, double x, double z) {
        double y = roads.y[sample];
        double height = y;
        double found = Math.hypot(x - roads.x[sample], z - roads.z[sample]);
        for (int j : roads.links[sample]) {
            double ex = roads.x[j] - roads.x[sample];
            double ez = roads.z[j] - roads.z[sample];
            double len = ex * ex + ez * ez;
            if (len < 1e-9) {
                continue;
            }
            double t = Math.clamp(((x - roads.x[sample]) * ex + (z - roads.z[sample]) * ez) / len, 0.0, 1.0);
            double q = Math.hypot(x - roads.x[sample] - t * ex, z - roads.z[sample] - t * ez);
            if (q < found) {
                found = q;
                height = y + t * (roads.y[j] - y);
            }
        }
        return new double[] {height, found};
    }

    private void finish(LandChunk out, int o, int i, int x, int z, double[] ground, int[] level, int[] road, double[] roadDist,
                        boolean[] river, int[] floorAt, int[] sites, boolean settled) {
        int g = floorAt[i];
        int brim = LandChunk.DRY;
        int steep = 0;
        for (int k : new int[] {i - 1, i + 1, i - EDGE, i + EDGE}) {
            brim = Math.max(brim, level[k]);
            steep = Math.max(steep, Math.abs(floorAt[k] - g));
        }
        out.water[o] = level[i];
        out.river[o] = river[i];
        out.terrain[o] = (byte) (level[i] == LandChunk.DRY ? relief.landAt(x, z) : relief.terrainAt(x, z)).ordinal();
        Ground cover = Ground.WILD;
        if (road[i] >= 0) {
            out.way[o] = roads.kind[road[i]];
        }
        if (level[i] == LandChunk.DRY) {
            // Never let water stand against open air.
            g = Math.max(g, brim);
            if (road[i] >= 0) {
                Road.Kind kind = roads.kind[road[i]];
                cover = kind == Road.Kind.HIGHWAY ? Ground.HIGHWAY : kind == Road.Kind.ROAD ? Ground.ROAD : Ground.TRACK;
                out.step[o] = kind != Road.Kind.TRACK && ground[i] - Math.floor(ground[i]) >= 0.5 && g == floorAt[i];
            } else if (roadDist[i] < 2.6) {
                cover = Ground.VERGE;
            }
        } else if (road[i] >= 0) {
            double y = project(road[i], x, z)[0];
            boolean parapet = roadDist[i] > 0;
            cover = parapet ? Ground.PARAPET : Ground.BRIDGE;
            out.deck[o] = (int) Math.floor(y + 1e-9);
            out.step[o] = !parapet && roads.kind[road[i]] != Road.Kind.TRACK && y - Math.floor(y) >= 0.5;
            out.pier[o] = road[i] % 4 == 0;
        }
        if (settled) {
            for (int s : sites) {
                Ground built = plans.get(s).coverAt(x, z);
                if (built != Ground.WILD) {
                    out.paving[o] = plans.get(s).paving();
                }
                if (built != Ground.WILD && (cover == Ground.WILD || cover == Ground.VERGE || built.isRoad() && cover.isRoad()
                        && built.ordinal() > cover.ordinal())) {
                    cover = built;
                }
            }
            if (cover == Ground.WILD) {
                for (int s : sites) {
                    if (plans.get(s).surfaces(x, z)) {
                        cover = Ground.VERGE;
                    }
                }
            }
            if (cover == Ground.WILD && Math.hypot(x - vault.x(), z - vault.z()) < Vault.PLATEAU - 2) {
                cover = Ground.VERGE;
            }
            for (Delve v : delves) {
                if (cover == Ground.WILD && Math.abs(x - v.x()) < 32 && Math.hypot(x - v.x(), z - v.z()) < Delve.PLATEAU - 1) {
                    cover = Ground.VERGE;
                }
            }
        }
        if (cover == Ground.MOAT) {
            g = (int) Math.floor(ground[i] + 0.5) - 4;
            out.water[o] = g + 3;
        }
        out.cover[o] = (byte) cover.ordinal();
        out.ground[o] = g;
        out.slope[o] = (byte) Math.min(127, steep);
    }
}
