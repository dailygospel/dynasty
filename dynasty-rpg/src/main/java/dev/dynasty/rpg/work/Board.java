package dev.dynasty.rpg.work;

import dev.dynasty.content.Good;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.strategy.economy.Counter;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Commoners;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Wayfaring;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Writes the notices on a settlement's board. They change every few days and follow what the world needs. A board goes through
 * every kind of work there is before one comes back, and through every tale of a kind before that is told again.
 */
public final class Board {
    /** Days a notice stays up. */
    public static final int LASTS = 3;
    /** Notices on a board, unless there is not work enough. */
    public static final int NOTICES = 4;
    private static final double NEAR = 1700;
    private static final long BASE = 1200;

    /**
     * What all notices of one board have in common.
     *
     * @param sim world
     * @param at settlement
     * @param goods goods that change hands on market day
     * @param told hideouts that belong to a story
     * @param tales what notices are about
     * @param rank who reads them: people trust somebody with a name with more, and pay for it
     * @param round how many times the notices have changed
     */
    private record Desk(Simulation sim, SettlementId at, List<Good> goods, Set<Integer> told, Tales tales, Rank rank, long round) {
        String id(Contract.Kind kind) {
            return kind.key() + "/" + at.value() + "/" + round;
        }

        long day() {
            return sim.state().day();
        }

        int tier() {
            return rank.ordinal();
        }
    }

    private Board() {
    }

    /**
     * @param sim world
     * @param at settlement
     * @param goods goods that change hands on market day
     * @param told hideouts that belong to a story; no notice speaks of them
     * @param tales what notices are about
     * @param rank what the world takes the reader for
     * @return offers of different kinds, all of which make sense here
     */
    public static List<Contract> offers(Simulation sim, SettlementId at, List<Good> goods, Set<Integer> told, Tales tales, Rank rank) {
        Desk d = new Desk(sim, at, goods, told, tales, rank, sim.state().day() / LASTS);
        RandomStreams streams = new RandomStreams(sim.map().settings().seed());
        List<Contract.Kind> kinds = kinds(sim.map().site(at).type(), streams.stream("work/order/" + at.value()));
        List<Contract> out = new ArrayList<>();
        for (int i = 0; i < kinds.size() && out.size() < NOTICES; i++) {
            long turn = d.round * NOTICES + i;
            Contract.Kind kind = kinds.get((int) (turn % kinds.size()));
            // What fills a gap comes up again next time in its own right, and then with a tale of its own.
            int early = i < NOTICES ? 0 : 1;
            offer(d, kind, turn / kinds.size() + at.value() + early, streams.stream("work/" + kind.key() + "/" + at.value(), d.round)).ifPresent(out::add);
        }
        return out;
    }

    /** What people of such a place put up notices for, in the order in which this one does. */
    private static List<Contract.Kind> kinds(SettlementType type, SplittableRandom rng) {
        EnumSet<Contract.Kind> all = EnumSet.allOf(Contract.Kind.class);
        switch (type) {
            case TOWN -> all.removeAll(EnumSet.of(Contract.Kind.HUNT, Contract.Kind.WATCH));
            case CASTLE -> all.removeAll(EnumSet.of(Contract.Kind.FORAGE, Contract.Kind.WATCH));
            default -> {
            }
        }
        List<Contract.Kind> out = new ArrayList<>(all);
        for (int i = out.size() - 1; i > 0; i--) {
            Collections.swap(out, i, rng.nextInt(i + 1));
        }
        return out;
    }

    /**
     * @param d board
     * @param kind kind of work
     * @param times how often it has been on offer here, so that the same tale is not told twice in a row
     * @param rng dice
     * @return such work; empty if there is none just now
     */
    private static Optional<Contract> offer(Desk d, Contract.Kind kind, long times, SplittableRandom rng) {
        Tale tale = pick(d.tales.all().get(kind), times);
        int home = d.at.value();
        return switch (kind) {
            case CLEAR -> clear(d, tale, rng);
            case DELIVER -> deliver(d, times, rng);
            case ESCORT -> escort(d, tale, rng);
            case LETTER -> letter(d, tale, rng);
            case BOUNTY -> {
                int band = 1 + d.tier();
                // Whoever has a price on their head goes by what people call them, not by a last name.
                String who = person(d, rng).split(" ")[0] + " " + pick(d.tales.epithets(), times * 5 + home);
                yield Optional.of(new Contract(d.id(kind), kind, home, home, "", 1, who, round(1500 + 550L * band + rng.nextInt(400)), 4 + band, d.day() + 7)
                        .about(tale.id(), band));
            }
            case HUNT -> {
                int wolves = 3 + d.tier() + rng.nextInt(2);
                yield Optional.of(new Contract(d.id(kind), kind, home, home, "", wolves, "", round(700 + 280L * wolves + rng.nextInt(200)), 3, d.day() + 6)
                        .about(tale.id(), 0));
            }
            case SEARCH -> {
                int band = tale.band() == 0 ? 0 : tale.band() + d.tier();
                yield Optional.of(new Contract(d.id(kind), kind, home, home, "", 1, "", round(1050 + 500L * band + rng.nextInt(300)), 2 + band, d.day() + 6)
                        .about(tale.id(), band));
            }
            case FORAGE -> Optional.of(new Contract(d.id(kind), kind, home, home, "", tale.units(), "", round(1050 + rng.nextInt(250)), 2, d.day() + 5)
                    .about(tale.id(), 0));
            case RESCUE -> {
                int band = 2 + d.tier();
                yield Optional.of(new Contract(d.id(kind), kind, home, home, "", 1, person(d, rng), round(1500 + 550L * band + rng.nextInt(400)), 4 + band, d.day() + 6)
                        .about(tale.id(), band));
            }
            case WATCH -> {
                int raiders = 3 + d.tier();
                yield Optional.of(new Contract(d.id(kind), kind, home, home, "", raiders, "", round(1100 + 420L * raiders + rng.nextInt(300)), 3 + d.tier(), d.day() + 4)
                        .about(tale.id(), 0));
            }
        };
    }

    private static <T> T pick(List<T> from, long times) {
        return from.get((int) Math.floorMod(times, (long) from.size()));
    }

    private static String person(Desk d, SplittableRandom rng) {
        return Commoners.stranger(d.sim.content().culture(d.sim.state().settlements().get(d.at).culture()), rng.nextBoolean(), rng);
    }

    private static Optional<Contract> clear(Desk d, Tale tale, SplittableRandom rng) {
        ContinentMap map = d.sim.map();
        SettlementSite home = map.site(d.at);
        return d.sim.state().outlaws().values().stream().filter(b -> b.strength() >= 3 && !d.told.contains(b.hideout()))
                .map(b -> Map.entry(b, distance(home, map.pointsOfInterest().get(b.hideout()))))
                .filter(e -> e.getValue() < NEAR * 1.3).min(Map.Entry.comparingByValue()).map(e -> {
                    OutlawBand b = e.getKey();
                    int count = Math.min(6, b.strength());
                    long pay = round(BASE + 450L * count + (long) (e.getValue() * 0.6) + rng.nextInt(300));
                    return new Contract(d.id(Contract.Kind.CLEAR), Contract.Kind.CLEAR, d.at.value(), b.hideout(), "", count, "", pay,
                            3 + count / 2, d.day() + 8).about(tale.id(), 0);
                });
    }

    private static Optional<Contract> deliver(Desk d, long times, SplittableRandom rng) {
        List<SettlementSite> near = neighbours(d.sim, d.at);
        if (near.isEmpty()) {
            return Optional.empty();
        }
        SettlementSite to = near.get(rng.nextInt(Math.min(3, near.size())));
        Settlement there = d.sim.state().settlements().get(to.id());
        Settlement here = d.sim.state().settlements().get(d.at);
        // They ask for something that is dear there and to be had here, though not for the very dearest every time.
        List<Good> wanted = d.goods.stream().filter(g -> Counter.buy(here, g, 6).units() == 6 && g.basePrice() < 800)
                .sorted(Comparator.comparingDouble((Good g) -> -(double) there.market().price().get(g) / g.basePrice()).thenComparing(Good::id)).limit(3).toList();
        if (wanted.isEmpty()) {
            return Optional.empty();
        }
        Good g = pick(wanted, times);
        Tale tale = pick(d.tales.all().get(Contract.Kind.DELIVER).stream().filter(t -> t.goods().isEmpty() || t.goods().contains(g.id().path())).toList(), times);
        int units = 4 + rng.nextInt(3);
        long cost = Counter.buy(here, g, units).pence();
        long pay = round(cost + BASE / 2 + (long) (way(d.sim, d.at, to.id()) * 0.7) + rng.nextInt(200));
        return Optional.of(new Contract(d.id(Contract.Kind.DELIVER), Contract.Kind.DELIVER, d.at.value(), to.id().value(), g.id().toString(), units, "", pay, 2,
                d.day() + 6).about(tale.id(), 0));
    }

    private static Optional<Contract> escort(Desk d, Tale tale, SplittableRandom rng) {
        List<SettlementSite> near = neighbours(d.sim, d.at);
        if (near.isEmpty()) {
            return Optional.empty();
        }
        SettlementSite to = near.get(rng.nextInt(Math.min(2, near.size())));
        int band = tale.band() == 0 ? 0 : tale.band() + d.tier();
        long pay = round(BASE + (long) way(d.sim, d.at, to.id()) + 400L * band + rng.nextInt(300));
        return Optional.of(new Contract(d.id(Contract.Kind.ESCORT), Contract.Kind.ESCORT, d.at.value(), to.id().value(), "", 1, person(d, rng), pay, 3 + band,
                d.day() + 5).about(tale.id(), band));
    }

    private static Optional<Contract> letter(Desk d, Tale tale, SplittableRandom rng) {
        List<SettlementSite> near = neighbours(d.sim, d.at);
        if (near.isEmpty()) {
            return Optional.empty();
        }
        SettlementSite to = near.get(rng.nextInt(near.size()));
        long pay = round(1000 + (long) (way(d.sim, d.at, to.id()) * 0.5) + rng.nextInt(200));
        return Optional.of(new Contract(d.id(Contract.Kind.LETTER), Contract.Kind.LETTER, d.at.value(), to.id().value(), "", 1, "", pay, 2,
                d.day() + Contract.LETTER_DAYS).about(tale.id(), 0));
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
