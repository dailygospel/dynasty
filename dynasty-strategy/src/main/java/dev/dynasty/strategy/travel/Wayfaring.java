package dev.dynasty.strategy.travel;

import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.SplittableRandom;

/**
 * Who is on the road. The head of every landed house visits other holdings with a few soldiers and comes home in between, and outlaws
 * gather in their hideouts where the land is badly guarded, which makes it less safe still. A party that comes close to a hideout thins it out.
 */
public final class Wayfaring {
    /** Blocks a party covers in an hour: a steady walk, so that anyone who meets one can keep up with it. */
    public static final double PACE = 170;
    /** Parties travel from this hour. */
    public static final int DAWN = 6;
    /** Parties make camp at this hour. */
    public static final int DUSK = 20;
    private static final double PATROL = 420;
    /** Security lost per day and outlaw by the settlement nearest to a camp, beyond the few there will always be. */
    private static final double MENACE = 0.05;
    private static final int USUAL = 3;

    private final ContinentMap map;
    private final RandomStreams streams;
    private final List<Integer> hideouts = new ArrayList<>();
    private final int[] nearest;

    /**
     * @param map continent
     * @param streams campaign randomness
     */
    public Wayfaring(ContinentMap map, RandomStreams streams) {
        this.map = map;
        this.streams = streams;
        List<PointOfInterest> all = map.pointsOfInterest();
        nearest = new int[all.size()];
        for (int i = 0; i < all.size(); i++) {
            PointOfInterest p = all.get(i);
            nearest[i] = map.sites().stream().min(Comparator.comparingDouble((SettlementSite s) -> StrictMath.hypot(s.x() - p.x(), s.z() - p.z()))
                    .thenComparing(SettlementSite::id)).orElseThrow().id().value();
            if (p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT) {
                hideouts.add(i);
            }
        }
    }

    /**
     * Puts the first parties and bands into a world that has none.
     *
     * @param state world
     * @param tick now
     */
    public void muster(WorldState state, long tick) {
        if (state.outlaws().isEmpty()) {
            SplittableRandom rng = streams.stream("travel/outlaws");
            for (int h : hideouts) {
                state.put(new OutlawBand(h, 3 + rng.nextInt(3), 0));
            }
        }
        if (state.parties().isEmpty()) {
            raise(state, tick);
        }
    }

    /**
     * Midnight: outlaws gather, soldiers rejoin, new heads of houses take to the road.
     *
     * @param state world
     * @param tick now
     */
    public void day(WorldState state, long tick) {
        SplittableRandom rng = streams.stream("travel/day", state.day());
        for (OutlawBand b : List.copyOf(state.outlaws().values())) {
            Settlement near = state.settlements().get(new SettlementId(nearest[b.hideout()]));
            if (!near.ruined()) {
                state.put(near.withSafer(MENACE * (USUAL - b.strength())));
            }
            // An empty or lawless countryside breeds more of them.
            double lawless = near.ruined() ? 0.9 : 1 - near.security() / 100;
            int most = (int) Math.round(3 + (OutlawBand.MOST - 3) * lawless);
            if (state.day() >= b.quietUntil() && b.strength() < most && rng.nextDouble() < 0.25 + 0.4 * lawless) {
                state.put(new OutlawBand(b.hideout(), b.strength() == 0 ? 3 : b.strength() + 1, b.quietUntil()));
            }
        }
        for (Party p : List.copyOf(state.parties().values())) {
            Clan clan = state.clans().get(state.lords().get(p.leader()).clan());
            if (!leads(state, clan, p.leader()) && !awaited(state, clan, p.leader())) {
                state.disband(p.leader());
            } else if (!p.marching() && p.soldiers() < size(clan)) {
                state.put(p.withSoldiers(p.soldiers() + 1));
            }
        }
        raise(state, tick);
    }

    /** Whoever a host counts on stays on the road to it, even if there is no more land to come home to. */
    private static boolean awaited(WorldState state, Clan clan, LordId lord) {
        return state.lords().get(lord).alive() && !clan.extinct() && state.isCalled(lord);
    }

    private static boolean leads(WorldState state, Clan clan, LordId lord) {
        Lord l = state.lords().get(lord);
        return l.alive() && !clan.extinct() && !clan.player() && clan.head().equals(lord) && l.ageOn(state.day()) >= Lord.ADULT
                && !state.holdings(clan.id()).isEmpty();
    }

    /**
     * @param clan a house
     * @return soldiers its head keeps
     */
    public static int size(Clan clan) {
        return 6 + clan.renown() / 60;
    }

    private void raise(WorldState state, long tick) {
        for (Clan c : state.clans().values()) {
            if (!c.extinct() && !state.parties().containsKey(c.head()) && !state.isCalled(c.head()) && leads(state, c, c.head())) {
                Settlement seat = seat(state, c);
                state.put(new Party(c.head(), size(c), seat.id(), List.of(), 0, tick + 6 + c.id().value() * 7L % 40));
            }
        }
    }

    /** Where a house is at home: its castle, or whatever it has if it has none. */
    private Settlement seat(WorldState state, Clan clan) {
        List<Settlement> own = state.holdings(clan.id());
        return own.stream().filter(s -> map.site(s.id()).type() == SettlementType.CASTLE).findFirst().orElse(own.getFirst());
    }

    /**
     * Every hour: parties move.
     *
     * @param state world
     * @param tick now
     */
    public void hour(WorldState state, long tick) {
        int hour = (int) (tick % CampaignDate.HOURS_PER_DAY);
        if (hour < DAWN || hour >= DUSK) {
            return;
        }
        SplittableRandom rng = streams.stream("travel/hour", tick);
        for (Party p : List.copyOf(state.parties().values())) {
            // Drawn for everyone, so that one lord's day never depends on another's.
            SplittableRandom own = rng.split();
            if (p.marching()) {
                Party moved = march(state, p, own, tick);
                state.put(moved);
                patrol(state, moved, own);
            } else if (tick >= p.restUntil() && !state.isCalled(p.leader())) {
                state.put(depart(state, p, own, tick));
            }
        }
    }

    private Party march(WorldState state, Party p, SplittableRandom rng, long tick) {
        double along = p.along() + PACE;
        SettlementId at = p.at();
        List<SettlementId> route = new ArrayList<>(p.route());
        double length = length(road(map, at, route.get(0)));
        if (along < length) {
            return new Party(p.leader(), p.soldiers(), at, route, along, p.restUntil());
        }
        at = route.remove(0);
        if (!route.isEmpty()) {
            return new Party(p.leader(), p.soldiers(), at, route, 0, tick);
        }
        Clan clan = state.clans().get(state.lords().get(p.leader()).clan());
        boolean home = !state.holdings(clan.id()).isEmpty() && seat(state, clan).id().equals(at);
        // Whoever has business with a lord has to find them at home now and then.
        return new Party(p.leader(), p.soldiers(), at, route, 0, tick + (home ? 48 + rng.nextInt(72) : 12 + rng.nextInt(24)));
    }

    private Party depart(WorldState state, Party p, SplittableRandom rng, long tick) {
        Clan clan = state.clans().get(state.lords().get(p.leader()).clan());
        List<Settlement> choice = new ArrayList<>(state.holdings(clan.id()));
        if (!choice.isEmpty() && rng.nextInt(4) > 0) {
            SettlementId home = seat(state, clan).id();
            List<SettlementId> back = home.equals(p.at()) ? List.of() : route(map, p.at(), home);
            if (!back.isEmpty()) {
                return new Party(p.leader(), p.soldiers(), p.at(), back, 0, tick);
            }
        }
        // Mostly their own land, now and then court.
        choice.add(state.settlements().get(state.kingdoms().get(clan.kingdom()).capital()));
        List<Settlement> realm = state.holdings(clan.kingdom());
        choice.add(realm.get(rng.nextInt(realm.size())));
        choice.removeIf(s -> s.id().equals(p.at()));
        if (choice.isEmpty()) {
            return new Party(p.leader(), p.soldiers(), p.at(), List.of(), 0, tick + 24);
        }
        List<SettlementId> route = route(map, p.at(), choice.get(rng.nextInt(choice.size())).id());
        return new Party(p.leader(), p.soldiers(), p.at(), route, 0, route.isEmpty() ? tick + 24 : tick);
    }

    private void patrol(WorldState state, Party p, SplittableRandom rng) {
        if (!p.marching() || p.soldiers() < 4) {
            return;
        }
        double[] at = p.position(map, 0);
        for (int h : hideouts) {
            PointOfInterest place = map.pointsOfInterest().get(h);
            OutlawBand b = state.outlaws().get(h);
            if (b.strength() > 0 && StrictMath.hypot(place.x() - at[0], place.z() - at[1]) < PATROL && rng.nextInt(3) == 0) {
                strike(state, b, 1 + rng.nextInt(2));
                state.put(p.withSoldiers(p.soldiers() - rng.nextInt(2)));
                return;
            }
        }
    }

    /**
     * Takes people from a band. An empty camp stays quiet for a while.
     *
     * @param state world
     * @param band band
     * @param fallen how many
     */
    public void strike(WorldState state, OutlawBand band, int fallen) {
        int left = Math.max(0, band.strength() - fallen);
        state.put(new OutlawBand(band.hideout(), left, state.day() + (left == 0 ? OutlawBand.QUIET : 1)));
    }

    /**
     * @param hideout position in {@code ContinentMap.pointsOfInterest()}
     * @return the settlement that suffers most from it
     */
    public SettlementId victim(int hideout) {
        return new SettlementId(nearest[hideout]);
    }

    /**
     * Where somebody is who follows the roads.
     *
     * @param map continent
     * @param at settlement they rest in, or left last
     * @param route settlements still to pass
     * @param along blocks covered on the way to the first of them
     * @return blocks: x, z and heading x, z
     */
    public static double[] position(ContinentMap map, SettlementId at, List<SettlementId> route, double along) {
        if (route.isEmpty()) {
            return new double[] {map.site(at).x(), map.site(at).z(), 0, 1};
        }
        Road road = road(map, at, route.get(0));
        List<Road.Point> points = road.from().equals(at) ? road.points() : road.points().reversed();
        double left = along;
        for (int i = 1; i < points.size(); i++) {
            Road.Point a = points.get(i - 1);
            Road.Point b = points.get(i);
            double step = StrictMath.hypot(b.x() - a.x(), b.z() - a.z());
            if (left <= step && step > 0) {
                double t = left / step;
                return new double[] {a.x() + t * (b.x() - a.x()), a.z() + t * (b.z() - a.z()), (b.x() - a.x()) / step, (b.z() - a.z()) / step};
            }
            left -= step;
        }
        Road.Point end = points.get(points.size() - 1);
        return new double[] {end.x(), end.z(), 0, 1};
    }

    /**
     * @param map continent
     * @param a one settlement
     * @param b its neighbour
     * @return the shortest road that joins them
     */
    public static Road road(ContinentMap map, SettlementId a, SettlementId b) {
        return map.roads().stream().filter(r -> r.from().equals(a) && r.to().equals(b) || r.from().equals(b) && r.to().equals(a))
                .min(Comparator.comparingDouble(Road::length)).orElseThrow();
    }

    /**
     * @param r road
     * @return blocks along its points, which is what a party walks; {@link Road#length()} also weighs the slopes
     */
    public static double length(Road r) {
        double sum = 0;
        for (int i = 1; i < r.points().size(); i++) {
            sum += StrictMath.hypot(r.points().get(i).x() - r.points().get(i - 1).x(), r.points().get(i).z() - r.points().get(i - 1).z());
        }
        return sum;
    }

    /**
     * The quickest way by road.
     *
     * @param map continent
     * @param from start
     * @param to goal
     * @return settlements to pass, the goal last; empty if there is no way or none is needed
     */
    public static List<SettlementId> route(ContinentMap map, SettlementId from, SettlementId to) {
        int n = map.sites().size();
        double[] far = new double[n];
        int[] via = new int[n];
        java.util.Arrays.fill(far, Double.MAX_VALUE);
        java.util.Arrays.fill(via, -1);
        record Step(int site, double far) {
        }
        PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingDouble(Step::far).thenComparingInt(Step::site));
        far[from.value()] = 0;
        open.add(new Step(from.value(), 0));
        while (!open.isEmpty()) {
            Step s = open.poll();
            if (s.far > far[s.site]) {
                continue;
            }
            for (Road r : map.roads()) {
                int a = r.from().value();
                int b = r.to().value();
                int next = a == s.site ? b : b == s.site ? a : -1;
                if (next >= 0 && s.far + r.length() < far[next]) {
                    far[next] = s.far + r.length();
                    via[next] = s.site;
                    open.add(new Step(next, far[next]));
                }
            }
        }
        ArrayDeque<SettlementId> out = new ArrayDeque<>();
        for (int s = to.value(); s >= 0 && s != from.value(); s = via[s]) {
            out.addFirst(new SettlementId(s));
            if (via[s] < 0) {
                return List.of();
            }
        }
        return List.copyOf(out);
    }
}
