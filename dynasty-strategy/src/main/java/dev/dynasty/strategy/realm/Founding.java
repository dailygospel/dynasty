package dev.dynasty.strategy.realm;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.Terrain;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.economy.GoodVector;
import dev.dynasty.strategy.economy.Market;
import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;
import java.util.TreeMap;

/** The dawn of recorded history: divides the land among cultures, names it, and seats the first noble houses. */
public final class Founding {
    /** The culture whose lands the player starts in. Every continent has one realm of it. */
    public static final DynastyId HOMELAND = DynastyId.of("ostrane");

    /** What founding needs to know about the land. */
    public interface Land {
        /** @return settlement sites, position = id */
        List<SettlementSite> sites();

        /** @return roads */
        List<Road> roads();

        /**
         * @param site a site
         * @return share of each terrain around it, indexed by ordinal
         */
        double[] surroundings(SettlementSite site);
    }

    private final GameContent content;
    private final Land land;
    private final int kingdoms;
    private final SplittableRandom rng;

    /**
     * @param content content
     * @param land the land
     * @param kingdoms number of kingdoms to found
     * @param rng randomness
     */
    public Founding(GameContent content, Land land, int kingdoms, SplittableRandom rng) {
        this.content = content;
        this.land = land;
        this.kingdoms = kingdoms;
        this.rng = rng;
    }

    /**
     * @param day founding day
     * @return the world on that day
     */
    public WorldState found(long day) {
        double[][] net = distances();
        int[] capitals = capitals(net);
        int[] realm = divide(net, capitals);
        Culture[] cultures = cultures(capitals);
        WorldState state = new WorldState(day);
        Houses houses = new Houses(content, state);
        Market empty = new Market(GoodVector.zero(content.goods().size()), GoodVector.zero(content.goods().size()),
                GoodVector.zero(content.goods().size()));
        String[] names = new String[land.sites().size()];
        for (SettlementSite s : land.sites()) {
            names[s.id().value()] = houses.names().place(cultures[realm[s.id().value()]], rng);
        }
        for (int k = 0; k < kingdoms; k++) {
            KingdomId kid = new KingdomId(k);
            int which = k;
            List<SettlementSite> own = new ArrayList<>(land.sites().stream()
                    .filter(s -> realm[s.id().value()] == which).toList());
            own.sort(Comparator.comparingInt((SettlementSite s) -> s.id().value() == capitals[which] ? 0 : 1)
                    .thenComparingInt(s -> -s.type().weight()).thenComparing(SettlementSite::id));
            int count = Math.clamp(Math.round(own.size() / 2.6f), 3, 7);
            List<ClanId> clans = new ArrayList<>();
            for (int c = 0; c < count; c++) {
                clans.add(houses.found(cultures[k], kid, c == 0 ? 400 + rng.nextInt(200) : 80 + rng.nextInt(260), rng).id());
            }
            for (int i = 0; i < own.size(); i++) {
                SettlementSite s = own.get(i);
                state.put(new Settlement(s.id(), s.type(), names[s.id().value()], cultures[k].id(), clans.get(i % count),
                        false, 0, 0, 50, 60, 50, 0, TaxPolicy.STANDARD, 0, empty));
            }
            Clan royal = state.clans().get(clans.get(0));
            List<String> taken = state.kingdoms().values().stream().map(Kingdom::name).toList();
            String name = Names.realm(cultures[k], names[capitals[k]], royal.name(), taken, rng);
            Lord ruler = state.lords().get(royal.head());
            state.put(ruler.withRegnal(1));
            state.put(new Kingdom(kid, name, cultures[k].id(), royal.id(), ruler.id(), new SettlementId(capitals[k]), 0,
                    day, false));
            houses.record(ChronicleKind.KINGDOM_FOUNDED, name, ruler.name(), royal.name());
        }
        return state;
    }

    /** All-pairs road distance. */
    private double[][] distances() {
        int n = land.sites().size();
        double[][] d = new double[n][n];
        for (int i = 0; i < n; i++) {
            Arrays.fill(d[i], 1e12);
            d[i][i] = 0;
        }
        for (Road r : land.roads()) {
            int a = r.from().value();
            int b = r.to().value();
            d[a][b] = Math.min(d[a][b], r.length());
            d[b][a] = d[a][b];
        }
        for (int k = 0; k < n; k++) {
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    d[i][j] = Math.min(d[i][j], d[i][k] + d[k][j]);
                }
            }
        }
        return d;
    }

    /** Picks towns that are far from each other, preferring fertile ones. */
    private int[] capitals(double[][] net) {
        List<SettlementSite> towns = land.sites().stream().filter(s -> s.type() == SettlementType.TOWN).toList();
        int[] out = new int[kingdoms];
        for (int k = 0; k < kingdoms; k++) {
            double best = -1;
            for (SettlementSite t : towns) {
                double near = 6000;
                for (int p = 0; p < k; p++) {
                    near = Math.min(near, net[t.id().value()][out[p]]);
                }
                double score = near * (0.7 + 0.3 * t.capacity() / SettlementType.TOWN.capacity());
                if (score > best) {
                    best = score;
                    out[k] = t.id().value();
                }
            }
        }
        return out;
    }

    /** The realm with the least land always claims next, taking the nearest free neighbour, so shares stay fair. */
    private int[] divide(double[][] net, int[] capitals) {
        int n = net.length;
        boolean[][] linked = new boolean[n][n];
        for (Road r : land.roads()) {
            linked[r.from().value()][r.to().value()] = true;
            linked[r.to().value()][r.from().value()] = true;
        }
        int[] realm = new int[n];
        Arrays.fill(realm, -1);
        int[] weight = new int[kingdoms];
        boolean[] stuck = new boolean[kingdoms];
        for (int k = 0; k < kingdoms; k++) {
            realm[capitals[k]] = k;
            weight[k] = SettlementType.TOWN.weight();
        }
        for (int left = n - kingdoms; left > 0;) {
            int k = -1;
            for (int j = 0; j < kingdoms; j++) {
                if (!stuck[j] && (k < 0 || weight[j] < weight[k])) {
                    k = j;
                }
            }
            int pick = -1;
            for (int i = 0; i < n; i++) {
                if (realm[i] < 0 && (pick < 0 || net[capitals[k]][i] < net[capitals[k]][pick])) {
                    boolean touches = false;
                    for (int j = 0; j < n && !touches; j++) {
                        touches = realm[j] == k && linked[i][j];
                    }
                    pick = touches ? i : pick;
                }
            }
            if (pick < 0) {
                stuck[k] = true;
                continue;
            }
            realm[pick] = k;
            weight[k] += land.sites().get(pick).type().weight() + 1;
            left--;
        }
        return realm;
    }

    /** Gives each kingdom the culture best suited to its heartland; no culture repeats until all are used. */
    private Culture[] cultures(int[] capitals) {
        Culture[] out = cultures(capitals, new Culture[kingdoms]);
        if (Arrays.stream(out).noneMatch(c -> c.id().equals(HOMELAND))) {
            // With fewer kingdoms than cultures the homeland can lose out: then it goes first instead.
            Culture home = content.culture(HOMELAND);
            Culture[] settled = new Culture[kingdoms];
            int best = 0;
            for (int k = 1; k < kingdoms; k++) {
                best = suits(home, capitals[k]) > suits(home, capitals[best]) ? k : best;
            }
            settled[best] = home;
            out = cultures(capitals, settled);
        }
        return out;
    }

    private double suits(Culture c, int capital) {
        double[] around = land.surroundings(land.sites().get(capital));
        double score = 0;
        for (Terrain t : Terrain.values()) {
            score += around[t.ordinal()] * c.preferredTerrain().getOrDefault(t, 0.0);
        }
        return score;
    }

    private Culture[] cultures(int[] capitals, Culture[] settled) {
        Culture[] out = settled.clone();
        TreeMap<DynastyId, Integer> used = new TreeMap<>();
        for (Culture c : settled) {
            if (c != null) {
                used.put(c.id(), 1);
            }
        }
        for (int round = used.size(); round < kingdoms; round++) {
            int bestK = -1;
            Culture best = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int k = 0; k < kingdoms; k++) {
                if (out[k] != null) {
                    continue;
                }
                double[] around = land.surroundings(land.sites().get(capitals[k]));
                for (Culture c : content.cultures()) {
                    double score = -100.0 * used.getOrDefault(c.id(), 0);
                    for (Terrain t : Terrain.values()) {
                        score += around[t.ordinal()] * c.preferredTerrain().getOrDefault(t, 0.0);
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        bestK = k;
                        best = c;
                    }
                }
            }
            out[bestK] = best;
            used.merge(best.id(), 1, Integer::sum);
        }
        return out;
    }
}
