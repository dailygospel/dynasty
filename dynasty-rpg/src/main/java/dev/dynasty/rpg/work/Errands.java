package dev.dynasty.rpg.work;

import dev.dynasty.content.Good;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;

/** What a lord would like to have done: always something that ails their own land just now. */
public final class Errands {
    /** Days a lord goes on wanting the same thing. */
    public static final int LASTS = 5;
    private static final double REACH = 2600;
    private static final int DAYS = 10;
    /** Fewer than this are a nuisance, not an errand. */
    private static final int BAND = 3;

    private Errands() {
    }

    /**
     * @param sim world
     * @param clan the lord's house
     * @param goods goods that change hands on market day
     * @param told hideouts that belong to a story; nobody is sent there for silver
     * @return what they ask for; empty if they have no land, or nothing ails it
     */
    public static Optional<Contract> of(Simulation sim, ClanId clan, List<Good> goods, Set<Integer> told) {
        List<Settlement> land = sim.state().holdings(clan);
        if (land.isEmpty()) {
            return Optional.empty();
        }
        long round = sim.state().day() / LASTS;
        SplittableRandom rng = new RandomStreams(sim.map().settings().seed()).stream("errand/" + clan.value(), round);
        String id = "lord/" + clan.value() + "/" + round;
        Optional<Contract> hunt = hunt(sim, land, clan, id, told, rng.split());
        Optional<Contract> fetch = fetch(sim, land, clan, id, goods, rng.split());
        // Outlaws are the more pressing trouble, but nobody talks of nothing else.
        return rng.nextInt(3) > 0 ? hunt.or(() -> fetch) : fetch.or(() -> hunt);
    }

    private static Optional<Contract> hunt(Simulation sim, List<Settlement> land, ClanId clan, String id, Set<Integer> told, SplittableRandom rng) {
        ContinentMap map = sim.map();
        return sim.state().outlaws().values().stream().filter(b -> b.strength() >= BAND && !told.contains(b.hideout()))
                .flatMap(b -> land.stream().map(s -> Map.entry(Map.entry(b, s), distance(map.site(s.id()), map.pointsOfInterest().get(b.hideout())))))
                .filter(e -> e.getValue() < REACH)
                .min(Comparator.comparingDouble((Map.Entry<Map.Entry<OutlawBand, Settlement>, Double> e) -> e.getValue())
                        .thenComparing(e -> e.getKey().getKey().hideout()).thenComparing(e -> e.getKey().getValue().id()))
                .map(e -> {
                    OutlawBand b = e.getKey().getKey();
                    int count = Math.min(8, b.strength());
                    long pay = (1800 + 520L * count + rng.nextInt(500)) / 50 * 50;
                    return new Contract(id, Contract.Kind.CLEAR, e.getKey().getValue().id().value(), b.hideout(), "", count, "", pay, 4 + count / 2,
                            sim.state().day() + DAYS, clan.value());
                });
    }

    private static Optional<Contract> fetch(Simulation sim, List<Settlement> land, ClanId clan, String id, List<Good> goods, SplittableRandom rng) {
        Settlement seat = land.stream().max(Comparator.comparingInt((Settlement s) -> s.type().weight()).thenComparing(Settlement::id, Comparator.reverseOrder()))
                .orElseThrow();
        // Whatever is dearest at home is what the kitchen or the armoury has run out of.
        return goods.stream().filter(g -> g.basePrice() < 800)
                .max(Comparator.comparingDouble((Good g) -> (double) seat.market().price().get(g) / g.basePrice()).thenComparing(Good::id)).map(g -> {
                    int units = 4 + rng.nextInt(4);
                    long pay = (1400 + units * Math.max(g.basePrice(), seat.market().price().get(g)) * 5 / 4) / 50 * 50;
                    return new Contract(id, Contract.Kind.DELIVER, seat.id().value(), seat.id().value(), g.id().toString(), units, "", pay, 3,
                            sim.state().day() + DAYS, clan.value());
                });
    }

    private static double distance(SettlementSite s, PointOfInterest p) {
        return StrictMath.hypot(s.x() - p.x(), s.z() - p.z());
    }
}
