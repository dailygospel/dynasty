package dev.dynasty.terrain.people;

import dev.dynasty.content.Culture;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.realm.Commoners;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.people.Resident.Rhythm;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.IntBinaryOperator;

/** Peoples a settlement from its plan: a bed for everybody, a trade for every workshop, hands for the fields and eyes on the gates. */
public final class Folk {
    private static final int TOWNSFOLK = 28;
    private static final Set<String> PAYING = Set.of("reeve", "innkeeper", "captain");

    private final SitePlan plan;
    private final IntBinaryOperator ground;
    private final SplittableRandom rng;
    private final Culture culture;
    private final Commoners names;
    private final Set<String> drawn = new HashSet<>();
    private final List<Bed> beds = new ArrayList<>();
    private final List<Resident> out = new ArrayList<>();
    private final List<Stop> evenings = new ArrayList<>();
    private final Spot heart;
    private int men;
    private int women;

    /** A bed and the house around it. */
    private record Bed(SitePlan.Piece house, Stop stop, Stop hearth) {
    }

    private Folk(SitePlan plan, Culture culture, IntBinaryOperator ground, RandomStreams streams) {
        this.plan = plan;
        this.culture = culture;
        names = new Commoners(culture, streams);
        this.ground = ground;
        rng = streams.stream("people/settlement", plan.info().site().id().value());
        heart = new Spot(plan.info().site().x(), plan.info().site().groundY(), plan.info().site().z(), 0);
    }

    /**
     * @param plan layout of the settlement
     * @param culture its people's culture, for their names
     * @param ground height of the ground by column
     * @param streams the campaign's randomness
     * @return everybody who lives there; nobody in a ruin
     */
    public static List<Resident> of(SitePlan plan, Culture culture, IntBinaryOperator ground, RandomStreams streams) {
        if (plan.info().ruined()) {
            return List.of();
        }
        Folk f = new Folk(plan, culture, ground, streams);
        f.house();
        switch (plan.info().site().type()) {
            case VILLAGE -> f.village();
            case TOWN -> f.town();
            case CASTLE -> f.castle();
        }
        // Last of all, so that nobody above comes out differently for it.
        f.below();
        return List.copyOf(f.out);
    }

    // ---- places

    private void house() {
        plan.pieces().stream().sorted(Comparator.comparingDouble(p -> Math.hypot(p.doorX() - heart.x(), p.doorZ() - heart.z()))).forEach(p -> {
            List<Stop> seats = stops(p, "seat", "sit");
            List<Stop> fires = stops(p, "hearth", "warm_hands");
            List<Stop> floors = stops(p, "floor", "");
            int i = 0;
            for (Stop b : stops(p, "bed", "sleep")) {
                List<Stop> home = !seats.isEmpty() ? seats : !fires.isEmpty() ? fires : floors;
                beds.add(new Bed(p, b, home.isEmpty() ? b : home.get(i++ % home.size())));
            }
        });
    }

    /** Places of one kind in a building. */
    private static List<Stop> stops(SitePlan.Piece p, String kind, String clip) {
        Optional<Spot> ladder = p.blueprint().anchors().stream().filter(a -> a.kind().equals("ladder")).findFirst().map(p::spot);
        List<Stop> found = new ArrayList<>();
        for (Anchor a : p.blueprint().anchors()) {
            if (a.kind().equals(kind)) {
                Rest rest = kind.equals("bed") ? Rest.LIE : kind.equals("seat") || kind.equals("throne") ? Rest.SIT : Rest.STAND;
                found.add(new Stop(p.spot(a), a.reachable() ? Optional.empty() : Optional.of(ladder.orElse(new Spot(p.doorX(), p.y(), p.doorZ(), 0))),
                        clip, rest));
            }
        }
        return found;
    }

    private List<SitePlan.Piece> pieces(String name) {
        return plan.pieces().stream().filter(p -> p.blueprint().id().contains(name)).toList();
    }

    private List<Stop> all(String building, String kind, String clip) {
        List<Stop> found = new ArrayList<>();
        pieces(building).forEach(p -> found.addAll(stops(p, kind, clip)));
        return found;
    }

    /** A place in front of a building's door, a little to one side. */
    private Stop before(SitePlan.Piece p, int aside, String clip) {
        int[] dx = {0, -1, 0, 1};
        int[] dz = {1, 0, -1, 0};
        int s = p.turns() & 3;
        int side = s + 1 & 3;
        // Not inside whatever is built next to the door; in the narrowest alleys the doorstep has to do.
        int x = p.doorX();
        int z = p.doorZ();
        for (int a : new int[] {aside, -aside, 0}) {
            int ax = p.doorX() + dx[s] + dx[side] * a;
            int az = p.doorZ() + dz[s] + dz[side] * a;
            if (plan.coverAt(ax, az) == Ground.MOAT) {
                // Between a moat and the gate there is a strip just wide enough to stand on.
                ax -= dx[s];
                az -= dz[s];
            }
            if (plan.coverAt(ax, az) != Ground.BUILDING && plan.coverAt(ax, az) != Ground.MOAT) {
                x = ax;
                z = az;
                break;
            }
        }
        if (plan.coverAt(x, z) == Ground.BUILDING && !p.blueprint().function().equals("gate")) {
            // Towns of the first edition have a few doors that open on a neighbour's wall.
            return square(Math.abs(aside));
        }
        return Stop.stand(new Spot(x, ground.applyAsInt(x, z), z, s), clip);
    }

    /** Two people meet on the square and talk. */
    private Stop square(int i) {
        double a = (i / 2) * 2.4 + 0.7;
        double r = plan.info().site().type() == SettlementType.TOWN ? 7 + i / 2 % 4 : 5;
        int x = heart.x() + (int) Math.round(r * StrictMath.cos(a));
        int z = heart.z() + (int) Math.round(r * StrictMath.sin(a));
        boolean second = (i & 1) == 1;
        for (int push = 0; push < 6 && !open(x, z); push++) {
            x += Integer.signum(x - heart.x());
            z += Integer.signum(z - heart.z());
        }
        if (!open(x, z)) {
            int[] free = nearest(x, z, 0);
            x = free[0];
            z = free[1];
        }
        int mx = second ? x + 2 : x;
        if (!open(mx, z)) {
            mx = x;
            z += second ? 2 : 0;
            if (!open(mx, z)) {
                int[] free = nearest(x, z - 2, 1);
                mx = free[0];
                z = free[1];
            }
            return Stop.stand(new Spot(mx, ground.applyAsInt(mx, z), z, second ? 2 : 0), second ? "arms_crossed" : "talk");
        }
        return Stop.stand(new Spot(mx, ground.applyAsInt(mx, z), z, second ? 1 : 3), second ? "arms_crossed" : "talk");
    }

    /** The open ground closest to a place, but at least so many steps from it. */
    private int[] nearest(int x, int z, int least) {
        for (int r = least; r < 40; r++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r && open(x + dx, z + dz)) {
                        return new int[] {x + dx, z + dz};
                    }
                }
            }
        }
        return new int[] {x, z};
    }

    private boolean open(int x, int z) {
        Ground g = plan.coverAt(x, z);
        return g.isRoad() || g == Ground.VERGE;
    }

    private List<Stop> fields(int count) {
        List<Stop> found = new ArrayList<>();
        int r = plan.reach();
        for (int tries = 0; tries < 4000 && found.size() < count; tries++) {
            int x = heart.x() + rng.nextInt(-r, r + 1);
            int z = heart.z() + rng.nextInt(-r, r + 1);
            if (plan.coverAt(x, z) == Ground.FIELD && plan.coverAt(x + 1, z) == Ground.FIELD && plan.coverAt(x, z + 1) == Ground.FIELD) {
                found.add(Stop.stand(new Spot(x, ground.applyAsInt(x, z), z, rng.nextInt(4)), "work_field"));
            }
        }
        return found;
    }

    // ---- people

    private Bed bed(String building) {
        for (Bed b : beds) {
            if (b.house.blueprint().id().contains(building)) {
                beds.remove(b);
                return b;
            }
        }
        return beds.isEmpty() ? null : beds.remove(0);
    }

    private void add(String role, Rhythm rhythm, String sleepsIn, List<Stop> work) {
        add(role, rhythm, sleepsIn, work, evenings);
    }

    private void add(String role, Rhythm rhythm, String sleepsIn, List<Stop> work, List<Stop> leisure) {
        if (work.isEmpty()) {
            return;
        }
        Bed b = rhythm == Rhythm.FIXTURE ? null : bed(sleepsIn);
        if (b == null && rhythm != Rhythm.FIXTURE) {
            return;
        }
        boolean woman = switch (role) {
            case "commoner", "merchant", "innkeeper" -> rng.nextInt(2) == 0;
            case "reeve" -> true;
            default -> false;
        };
        Stop home = b == null ? work.get(0) : b.hearth;
        out.add(new Resident(out.size(), role, name(role, woman), woman, rng.nextInt(1 << 16), rhythm, b == null ? work.get(0) : b.stop, home, work, leisure));
    }

    /**
     * Names used to be drawn here. The draws are still made, because everything drawn after them, from faces to workplaces,
     * would come out differently in campaigns that are under way.
     */
    private void drawn(boolean woman) {
        List<String> pool = woman ? culture.names().female() : culture.names().male();
        for (int i = 0; i < 30 && !drawn.add(pool.get(rng.nextInt(pool.size()))); i++) {
            // Drawn again until it was a new one.
        }
    }

    /** Whoever hands out work comes first, so that a player who goes from one to the next never meets the same name twice. */
    private String name(String role, boolean woman) {
        drawn(woman);
        return names.of(plan.info().site().id(), woman, PAYING.contains(role) ? 0 : woman ? ++women : ++men);
    }

    private void village() {
        evenings.addAll(all("longhouse", "seat", "sit_drink"));
        for (int i = 0; i < 6; i++) {
            evenings.add(square(i + 2));
        }
        evenings.addAll(all("chapel", "seat", "sit").stream().limit(3).toList());
        add("reeve", Rhythm.LABOUR, "longhouse", List.of(square(0)), List.of(square(0)));
        add("priest", Rhythm.LABOUR, "cottage", join(all("chapel", "altar", "pray"), all("chapel", "lectern", "")));
        add("smith", Rhythm.LABOUR, "smithy", join(all("smithy", "anvil", "work_hammer"), all("smithy", "bench", "work_counter")));
        for (SitePlan.Piece stall : pieces("stall")) {
            add("merchant", Rhythm.LABOUR, "cottage", stops(stall, "counter", "work_counter"));
        }
        watch(2, "cottage", List.of());
        List<Stop> soil = fields(24);
        List<Stop> yard = join(all("barn", "fodder", "work_field"), all("windmill", "floor", "work_counter"));
        List<Stop> chores = join(all("cottage", "bench", "work_counter"), all("longhouse", "hearth", "warm_hands"));
        for (int i = 0; !beds.isEmpty() && i < 16; i++) {
            List<Stop> work = new ArrayList<>();
            if (i % 4 == 3 || soil.isEmpty()) {
                work.addAll(some(yard, 2));
                work.addAll(some(chores, 2));
                pieces("cottage").stream().skip(i % 5).findFirst().ifPresent(p -> work.add(before(p, 1, "work_sweep")));
            } else {
                work.addAll(some(soil, 3));
            }
            add("commoner", Rhythm.LABOUR, "", work);
        }
    }

    private void town() {
        List<Stop> inn = all("town/inn", "seat", "sit_drink");
        // One table is kept for somebody who watches the door.
        evenings.addAll(inn.subList(Math.min(1, inn.size()), inn.size()));
        for (int i = 0; i < 10; i++) {
            evenings.add(square(i + 2));
        }
        evenings.addAll(all("church", "seat", "sit").stream().limit(6).toList());
        add("magister", Rhythm.FIXTURE, "", all("guild_hall", "sage", ""));
        add("merchant", Rhythm.LABOUR, "house", all("guild_hall", "clerk", "work_counter"));
        add("innkeeper", Rhythm.TAVERN, "town/inn", all("town/inn", "counter", "work_counter"));
        add("priest", Rhythm.LABOUR, "house", join(all("church", "altar", "pray"), all("church", "lectern", "")));
        add("smith", Rhythm.LABOUR, "smithy", join(all("smithy", "anvil", "work_hammer"), all("smithy", "bench", "work_counter")));
        for (SitePlan.Piece stall : pieces("stall")) {
            add("merchant", Rhythm.LABOUR, "house", stops(stall, "counter", "work_counter"));
        }
        watch(8, "house", List.of(square(0), square(1)));
        List<Stop> soil = fields(10);
        List<Stop> chores = new ArrayList<>(all("house", "bench", "work_counter"));
        for (int i = 0; !beds.isEmpty() && out.size() < TOWNSFOLK; i++) {
            List<Stop> work = new ArrayList<>(some(i % 4 == 0 ? soil : chores, 2));
            work.add(square(12 + i));
            work.add(before(beds.get(0).house, 1, "work_sweep"));
            add("commoner", Rhythm.LABOUR, "", work);
        }
    }

    private void castle() {
        evenings.addAll(all("great_hall", "seat", "sit_drink"));
        evenings.addAll(all("barracks", "seat", "sit"));
        // A great keep has a throne room; elsewhere the lord holds court in the hall.
        List<Stop> court = all("keep", "throne", "sit");
        if (court.isEmpty()) {
            court = all("great_hall", "throne", "sit");
        }
        add("lord", Rhythm.LABOUR, "keep", court, all("great_hall", "hearth", "warm_hands"));
        add("captain", Rhythm.LABOUR, "barracks", join(all("barracks", "captain", "arms_crossed"), List.of(square(1))));
        add("smith", Rhythm.LABOUR, "barracks", join(all("forge", "anvil", "work_hammer"), all("forge", "bench", "work_counter")));
        add("commoner", Rhythm.LABOUR, "barracks", join(all("stable", "fodder", "work_field"), all("stable", "floor", "work_sweep")));
        add("commoner", Rhythm.LABOUR, "keep", join(all("great_hall", "hearth", "warm_hands"), all("great_hall", "floor", "work_sweep")));
        watch(pieces("barracks").size() > 1 ? 16 : 8, "barracks", List.of(square(2), square(5)));
    }

    /** Who works, watches and waits under the ground. */
    private void below() {
        plan.below("gaol").filter(p -> plan.info().site().id().value() % 3 != 0)
                .ifPresent(p -> add("commoner", Rhythm.FIXTURE, "", stops(p, "prisoner", "arms_crossed")));
        SitePlan.Piece vault = plan.below("undercroft").orElse(null);
        if (vault == null) {
            return;
        }
        List<Stop> seats = stops(vault, "seat", "sit");
        List<Stop> fires = stops(vault, "hearth", "warm_hands");
        List<Stop> benches = stops(vault, "bench", "work_counter");
        List<Stop> stores = join(stops(vault, "cellarer", "work_counter"), stops(vault, "fodder", "work_field"));
        List<Stop> rounds = stops(vault, "round", "");
        beds.clear();
        int i = 0;
        for (Stop b : stops(vault, "bed", "sleep")) {
            beds.add(new Bed(vault, b, seats.get(i++ % seats.size())));
        }
        List<Bed> guards = List.copyOf(beds.subList(beds.size() - 2, beds.size()));
        beds.removeAll(guards);
        // A cook and a helper, two who see to the stores, and somebody who sweeps up after all of them.
        add("commoner", Rhythm.LABOUR, "", join(fires, benches), seats);
        add("commoner", Rhythm.LABOUR, "", join(benches, stores), seats);
        add("commoner", Rhythm.LABOUR, "", stores, seats);
        add("commoner", Rhythm.LABOUR, "", join(stores, benches), seats);
        add("commoner", Rhythm.LABOUR, "", stops(vault, "round", "work_sweep"), seats);
        // One looks after the prisoners and one after the silver, and both walk the galleries. Neither can be in two places.
        beds.clear();
        beds.addAll(guards);
        add("guard", Rhythm.WATCH, "", join(stops(vault, "warder", "arms_crossed"), rounds), seats);
        add("guard", Rhythm.WATCH, "", join(stops(vault, "sentry", ""), rounds), seats);
        for (Stop cell : stops(vault, "prisoner", "arms_crossed")) {
            add("commoner", Rhythm.FIXTURE, "", List.of(cell));
        }
    }

    /** Guards: pairs on every gate, then on the rounds. */
    private void watch(int count, String sleepIn, List<Stop> rounds) {
        List<Stop> gates = new ArrayList<>();
        for (SitePlan.Piece g : pieces("gatehouse")) {
            gates.add(before(g, 4, ""));
            gates.add(before(g, -4, ""));
        }
        if (gates.isEmpty()) {
            // An open village watches the roads and the edge of the fields.
            for (SitePlan.Piece p : plan.pieces().reversed()) {
                if (gates.size() < 4 && !p.blueprint().function().equals("market")) {
                    gates.add(before(p, 2, "arms_crossed"));
                }
            }
        }
        for (int i = 0; i < count; i++) {
            // Two shifts share each post.
            List<Stop> posts = new ArrayList<>(List.of(gates.get(i / 2 % gates.size())));
            if (i % 4 >= 2 && !rounds.isEmpty()) {
                posts.addAll(rounds);
            }
            add("guard", Rhythm.WATCH, sleepIn, posts);
        }
    }

    private List<Stop> some(List<Stop> from, int count) {
        List<Stop> found = new ArrayList<>();
        for (int i = 0; i < count && !from.isEmpty(); i++) {
            found.add(from.get(rng.nextInt(from.size())));
        }
        return found;
    }

    private static List<Stop> join(List<Stop> a, List<Stop> b) {
        List<Stop> both = new ArrayList<>(a);
        both.addAll(b);
        return both;
    }
}
