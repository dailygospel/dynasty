package dev.dynasty.rpg.work;

import dev.dynasty.content.Good;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.economy.Counter;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Wayfaring;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/** Writes the notices on a settlement's board. They change every few days and follow what the world needs. */
public final class Board {
    /** Days a notice stays up. */
    public static final int LASTS = 3;
    private static final double NEAR = 1700;
    private static final long BASE = 1200;

    private Board() {
    }

    /**
     * @param sim world
     * @param at settlement
     * @param goods goods that change hands on market day
     * @param told hideouts that belong to a story; no notice speaks of them
     * @return one offer of each kind that makes sense here
     */
    public static List<Contract> offers(Simulation sim, SettlementId at, List<Good> goods, Set<Integer> told) {
        long round = sim.state().day() / LASTS;
        SplittableRandom rng = new RandomStreams(sim.map().settings().seed()).stream("work/" + at.value(), round);
        List<Contract> out = new ArrayList<>();
        clear(sim, at, told, rng.split(), round, out);
        deliver(sim, at, goods, rng.split(), round, out);
        escort(sim, at, rng.split(), round, out);
        return out;
    }

    private static void clear(Simulation sim, SettlementId at, Set<Integer> told, SplittableRandom rng, long round, List<Contract> out) {
        ContinentMap map = sim.map();
        SettlementSite home = map.site(at);
        sim.state().outlaws().values().stream().filter(b -> b.strength() >= 3 && !told.contains(b.hideout()))
                .map(b -> Map.entry(b, distance(home, map.pointsOfInterest().get(b.hideout()))))
                .filter(e -> e.getValue() < NEAR * 1.3).min(Map.Entry.comparingByValue()).ifPresent(e -> {
                    OutlawBand b = e.getKey();
                    int count = Math.min(6, b.strength());
                    long pay = round(BASE + 450L * count + (long) (e.getValue() * 0.6) + rng.nextInt(300));
                    out.add(new Contract("clear/" + at.value() + "/" + round, Contract.Kind.CLEAR, at.value(), b.hideout(), "", count, "", pay,
                            3 + count / 2, sim.state().day() + 8));
                });
    }

    private static void deliver(Simulation sim, SettlementId at, List<Good> goods, SplittableRandom rng, long round, List<Contract> out) {
        List<SettlementSite> near = neighbours(sim, at);
        if (near.isEmpty()) {
            return;
        }
        SettlementSite to = near.get(rng.nextInt(Math.min(3, near.size())));
        Settlement there = sim.state().settlements().get(to.id());
        Settlement here = sim.state().settlements().get(at);
        // They ask for what is dear there and to be had here.
        goods.stream().filter(g -> Counter.buy(here, g, 6).units() == 6 && g.basePrice() < 800)
                .max(Comparator.comparingDouble((Good g) -> (double) there.market().price().get(g) / g.basePrice()).thenComparing(Good::id))
                .ifPresent(g -> {
                    int units = 4 + rng.nextInt(3);
                    long cost = Counter.buy(here, g, units).pence();
                    long pay = round(cost + BASE / 2 + (long) (way(sim, at, to.id()) * 0.7) + rng.nextInt(200));
                    out.add(new Contract("deliver/" + at.value() + "/" + round, Contract.Kind.DELIVER, at.value(), to.id().value(), g.id().toString(),
                            units, "", pay, 2, sim.state().day() + 6));
                });
    }

    private static void escort(Simulation sim, SettlementId at, SplittableRandom rng, long round, List<Contract> out) {
        List<SettlementSite> near = neighbours(sim, at);
        if (near.isEmpty()) {
            return;
        }
        SettlementSite to = near.get(rng.nextInt(Math.min(2, near.size())));
        var names = sim.content().culture(sim.state().settlements().get(at).culture()).names();
        boolean female = rng.nextBoolean();
        List<String> pool = female ? names.female() : names.male();
        String who = pool.get(rng.nextInt(pool.size()));
        long pay = round(BASE + (long) way(sim, at, to.id()) + rng.nextInt(300));
        out.add(new Contract("escort/" + at.value() + "/" + round, Contract.Kind.ESCORT, at.value(), to.id().value(), "", 1, who, pay, 3,
                sim.state().day() + 5));
    }

    private static List<SettlementSite> neighbours(Simulation sim, SettlementId at) {
        SettlementSite home = sim.map().site(at);
        return sim.map().sites().stream().filter(s -> !s.id().equals(at) && !sim.state().settlements().get(s.id()).ruined())
                .filter(s -> StrictMath.hypot(s.x() - home.x(), s.z() - home.z()) < NEAR && !Wayfaring.route(sim.map(), at, s.id()).isEmpty())
                .sorted(Comparator.comparingDouble((SettlementSite s) -> way(sim, at, s.id())).thenComparing(SettlementSite::id)).limit(4).toList();
    }

    private static double way(Simulation sim, SettlementId a, SettlementId b) {
        double sum = 0;
        SettlementSite at = sim.map().site(a);
        for (SettlementId next : Wayfaring.route(sim.map(), a, b)) {
            SettlementSite s = sim.map().site(next);
            sum += StrictMath.hypot(s.x() - at.x(), s.z() - at.z());
            at = s;
        }
        return sum;
    }

    private static double distance(SettlementSite s, PointOfInterest p) {
        return StrictMath.hypot(s.x() - p.x(), s.z() - p.z());
    }

    private static long round(long pence) {
        return pence / 50 * 50;
    }
}
