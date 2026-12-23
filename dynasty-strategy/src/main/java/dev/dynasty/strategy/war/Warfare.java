package dev.dynasty.strategy.war;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.Trait;
import dev.dynasty.content.TroopKind;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.travel.Wayfaring;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeSet;

/**
 * Crowns that fall out raise their hosts. The attacker marches on the nearest holding of the enemy, the defender to where
 * the blow will fall; where they meet they draw up, and fight on the next day that is long enough. After a few battles
 * both have had enough for a while.
 */
public final class Warfare {
    /** Blocks a host covers in an hour. */
    public static final double PACE = 150;
    /** Hours two hosts stand across from each other before they fight, at least. */
    public static final int FACING = 5;
    /** First day of a campaign on which a war may begin; it always does, so that nobody waits for one in vain. */
    static final int FIRST = 3;
    /** Where the story begins: the first war concerns these people, if they have neighbours. */
    private static final DynastyId HOME = DynastyId.of("ostrane");

    private static final int GATHER = 44;
    private static final int WAIT = 26;
    private static final double MEET = 420;
    private static final int MOST_LORDS = 6;
    private static final int MOST_PRESSED = 70;
    private static final double REACH = 4000;
    /** Days two crowns leave each other alone after a war. */
    public static final int TRUCE = 24;
    /** Hours of the day at which battles begin. */
    private static final int EARLIEST = 8;
    private static final int LATEST = 15;

    private final ContinentMap map;
    private final RandomStreams streams;
    private final GameContent content;
    private final Resolver resolver;

    /**
     * @param content content
     * @param map continent
     * @param streams campaign randomness
     */
    public Warfare(GameContent content, ContinentMap map, RandomStreams streams) {
        this.content = content;
        this.map = map;
        this.streams = streams;
        this.resolver = new Resolver(Strengths.loadBundled());
    }

    // ---- days

    /**
     * Midnight: the dead leave their hosts, quarrels begin and end.
     *
     * @param state world
     * @param tick now
     */
    public void day(WorldState state, long tick) {
        bury(state, tick);
        for (War w : List.copyOf(state.wars().values())) {
            if (state.kingdoms().get(w.pair().a()).fallen() || state.kingdoms().get(w.pair().b()).fallen()) {
                recall(state, w, tick);
                state.end(w.pair());
            } else if (!w.open()) {
                if (state.day() >= w.truce()) {
                    state.end(w.pair());
                }
            } else if (hosts(state, w).isEmpty()) {
                if (w.won() >= 2 || w.lost() >= 2 || w.won() + w.lost() >= 3 || state.day() - w.begun() > 60) {
                    peace(state, w);
                } else if (state.day() >= w.next()) {
                    raise(state, w, tick);
                }
            }
        }
        quarrel(state);
    }

    private void quarrel(WorldState state) {
        SplittableRandom rng = streams.stream("war/quarrel", state.day());
        long open = state.wars().values().stream().filter(War::open).count();
        List<Kingdom> standing = state.standingKingdoms();
        boolean first = state.wars().isEmpty() && state.aftermaths().isEmpty() && state.day() >= FIRST;
        KingdomPair chosen = null;
        KingdomId attacker = null;
        double worst = Double.MAX_VALUE;
        TreeSet<KingdomPair> borders = borders(state);
        for (KingdomPair p : borders) {
            // Drawn for everybody, so that one quarrel never decides another.
            double dice = rng.nextDouble();
            boolean turn = rng.nextBoolean();
            if (state.wars().containsKey(p) || busy(state, p.a()) || busy(state, p.b())) {
                continue;
            }
            double feeling = state.relations().getOrDefault(p, 0.0);
            double a = temper(state, p.a());
            double b = temper(state, p.b());
            if (first) {
                boolean home = state.kingdoms().get(p.a()).culture().equals(HOME) || state.kingdoms().get(p.b()).culture().equals(HOME);
                double score = feeling - (home ? 1000 : 0);
                if (score < worst) {
                    worst = score;
                    chosen = p;
                    attacker = a > b || a == b && turn ? p.a() : p.b();
                }
            } else if (chosen == null && open < Math.max(1, standing.size() / 3) && dice < 0.0025 + Math.max(0, -feeling - 5) * 0.00045 + Math.max(0, Math.max(a, b)) * 0.004) {
                chosen = p;
                attacker = a > b || a == b && turn ? p.a() : p.b();
            }
        }
        if (chosen != null) {
            declare(state, chosen, attacker);
        }
    }

    private static void declare(WorldState state, KingdomPair pair, KingdomId attacker) {
        War w = new War(pair, attacker, state.day(), 0, 0, state.day() + 1, -1);
        state.put(w);
        state.changeRelation(pair, -15);
        record(state, ChronicleKind.WAR_DECLARED, name(state, attacker), name(state, w.defender()));
    }

    /**
     * Lets a crown fall out with the neighbour it likes least, truce or no truce.
     *
     * @param state world
     * @param crown a kingdom
     * @return whether it did; not if it is at war already or has no neighbour with time for one
     */
    public boolean provoke(WorldState state, KingdomId crown) {
        if (busy(state, crown)) {
            return false;
        }
        KingdomPair with = borders(state).stream().filter(p -> p.a().equals(crown) || p.b().equals(crown))
                .filter(p -> !busy(state, p.a().equals(crown) ? p.b() : p.a()))
                .min(Comparator.comparingDouble((KingdomPair p) -> state.relations().getOrDefault(p, 0.0)).thenComparing(Comparator.naturalOrder())).orElse(null);
        if (with == null) {
            return false;
        }
        KingdomId other = with.a().equals(crown) ? with.b() : with.a();
        declare(state, with, temper(state, crown) > temper(state, other) ? crown : other);
        return true;
    }

    private static boolean busy(WorldState state, KingdomId k) {
        return state.wars().values().stream().anyMatch(w -> w.open() && w.involves(k));
    }

    private static double temper(WorldState state, KingdomId k) {
        var t = state.lords().get(state.kingdoms().get(k).ruler()).traits();
        return (t.contains(Trait.AMBITIOUS) ? 1 : 0) + (t.contains(Trait.WRATHFUL) ? 1 : 0) + (t.contains(Trait.CRUEL) ? 0.5 : 0)
                - (t.contains(Trait.CAUTIOUS) ? 1 : 0) - (t.contains(Trait.PATIENT) ? 0.5 : 0);
    }

    private TreeSet<KingdomPair> borders(WorldState state) {
        TreeSet<KingdomPair> out = new TreeSet<>();
        for (Road r : map.roads()) {
            Settlement a = state.settlements().get(r.from());
            Settlement b = state.settlements().get(r.to());
            if (!a.ruined() && !b.ruined() && !state.kingdomOf(a).equals(state.kingdomOf(b))) {
                out.add(KingdomPair.of(state.kingdomOf(a), state.kingdomOf(b)));
            }
        }
        return out;
    }

    private void peace(WorldState state, War w) {
        KingdomId winner = w.won() > w.lost() ? w.attacker() : w.defender();
        KingdomId loser = winner.equals(w.attacker()) ? w.defender() : w.attacker();
        if (w.won() != w.lost()) {
            // Whoever sues for peace pays for it.
            Kingdom from = state.kingdoms().get(loser);
            Kingdom to = state.kingdoms().get(winner);
            long price = from.treasury() / 8;
            state.put(from.withTreasury(from.treasury() - price));
            state.put(to.withTreasury(to.treasury() + price));
        }
        state.put(w.ended(state.day() + TRUCE));
        state.changeRelation(w.pair(), 22);
        record(state, ChronicleKind.TRUCE_MADE, name(state, winner), name(state, loser));
    }

    // ---- hosts

    private static List<Host> hosts(WorldState state, War w) {
        return state.hosts().values().stream().filter(h -> w.involves(h.crown()) && w.involves(h.against())).toList();
    }

    private void raise(WorldState state, War w, long tick) {
        Settlement[] ends = nearest(state, w.attacker(), w.defender());
        if (ends == null) {
            return;
        }
        Host a = call(state, w.attacker(), w.defender(), ends[0], tick);
        Host b = call(state, w.defender(), w.attacker(), ends[1], tick);
        if (a == null || b == null) {
            // One side has nobody to send: the other takes what it can carry. Neither: they glare at each other a while.
            state.put(w.later(state.day() + 5));
            return;
        }
        a = swell(state, a, b.called().size());
        b = swell(state, b, a.called().size());
        for (Host h : List.of(a, b)) {
            state.put(h);
            record(state, ChronicleKind.HOST_RAISED, name(state, h.crown()), state.lords().get(h.marshal()).name(), name(state, h.against()));
        }
    }

    /** The two holdings, one of each crown, that lie closest together. */
    private Settlement[] nearest(WorldState state, KingdomId one, KingdomId two) {
        Settlement[] best = null;
        double least = Double.MAX_VALUE;
        for (Settlement a : state.holdings(one)) {
            for (Settlement b : state.holdings(two)) {
                SettlementSite s = map.site(a.id());
                SettlementSite t = map.site(b.id());
                double d = StrictMath.hypot(s.x() - t.x(), s.z() - t.z());
                if (d < least && !Wayfaring.route(map, a.id(), b.id()).isEmpty()) {
                    least = d;
                    best = new Settlement[] {a, b};
                }
            }
        }
        return best;
    }

    private Host call(WorldState state, KingdomId crown, KingdomId against, Settlement rally, long tick) {
        record Answer(LordId lord, double far) {
        }
        List<Answer> answers = new ArrayList<>();
        for (Party p : state.parties().values()) {
            Lord l = state.lords().get(p.leader());
            if (!state.clans().get(l.clan()).kingdom().equals(crown)) {
                continue;
            }
            double far = distance(p, rally.id());
            if (far < REACH) {
                answers.add(new Answer(p.leader(), far));
            }
        }
        if (answers.isEmpty()) {
            return null;
        }
        answers.sort(Comparator.comparingDouble(Answer::far).thenComparing(Answer::lord));
        List<LordId> called = answers.stream().limit(MOST_LORDS).map(Answer::lord).toList();
        LordId ruler = state.kingdoms().get(crown).ruler();
        LordId marshal = called.stream().max(Comparator.comparingInt((LordId id) -> state.lords().get(id).skills().martial() + (id.equals(ruler) ? 5 : 0))
                .thenComparing(Comparator.reverseOrder())).orElseThrow();
        List<Contingent> all = new ArrayList<>();
        for (LordId id : called) {
            Party p = state.parties().get(id);
            Contingent c = new Contingent(id, levy(state, id, p.soldiers(), id.equals(ruler)), false);
            all.add(id.equals(marshal) ? 0 : all.size(), c);
            // They come by the road they are on: a party between two places first reaches the next one.
            List<SettlementId> way = new ArrayList<>();
            SettlementId from = p.at();
            if (p.marching()) {
                from = p.route().getFirst();
                way.add(from);
            }
            way.addAll(Wayfaring.route(map, from, rally.id()));
            state.put(new Party(id, p.soldiers(), p.at(), way, p.along(), tick));
        }
        return new Host(state.nextHost(), crown, against, marshal, Host.Stage.GATHERING, all, rally.id(), List.of(), 0, tick + GATHER);
    }

    /** Whoever is badly outnumbered knocks on more doors, and brings people who would rather have stayed at home. */
    private Host swell(WorldState state, Host h, int enemy) {
        int more = Math.min(MOST_PRESSED, (int) (enemy * 0.8) - h.called().size());
        if (more <= 0) {
            return h;
        }
        Map<TroopKind, Double> called = new EnumMap<>(TroopKind.class);
        content.culture(state.kingdoms().get(h.crown()).culture()).muster().forEach((k, w) -> called.put(k, k == TroopKind.LEVY ? w : k.tier() == 2 && !k.rides() ? w * 0.6 : 0));
        List<Contingent> all = new ArrayList<>(h.contingents());
        all.set(0, all.getFirst().with(all.getFirst().troops().plus(Roster.share(called, more))));
        return h.with(all);
    }

    private double distance(Party p, SettlementId to) {
        SettlementId from = p.marching() ? p.route().getFirst() : p.at();
        double d = 0;
        SettlementId at = from;
        for (SettlementId next : Wayfaring.route(map, from, to)) {
            d += Wayfaring.length(Wayfaring.road(map, at, next));
            at = next;
        }
        return at.equals(to) ? d : Double.MAX_VALUE;
    }

    /** A lord brings the soldiers of the household and calls up the villages. */
    private Roster levy(WorldState state, LordId lord, int household, boolean ruler) {
        Clan clan = state.clans().get(state.lords().get(lord).clan());
        Culture culture = content.culture(clan.culture());
        Map<TroopKind, Double> trained = new EnumMap<>(TroopKind.class);
        Map<TroopKind, Double> called = new EnumMap<>(TroopKind.class);
        culture.muster().forEach((k, w) -> {
            trained.put(k, k == TroopKind.LEVY ? 0 : k.tier() == 3 ? w * (ruler ? 2.2 : 1.3) : w);
            called.put(k, k == TroopKind.LEVY ? w * 1.5 : k.tier() == 2 && !k.rides() ? w * 0.45 : 0);
        });
        int militia = 0;
        for (Settlement s : state.holdings(clan.id())) {
            militia += s.militia();
        }
        int folk = Math.clamp(10 + militia * 2L / 5, 10, 44);
        return Roster.share(trained, household + (ruler ? 12 : 0)).plus(Roster.share(called, folk));
    }

    private void bury(WorldState state, long tick) {
        for (int id : state.hosts().values().stream().map(Host::id).toList()) {
            // Read afresh: an enemy who scattered this very night has already sent this host home.
            Host h = state.hosts().get(id);
            if (h == null) {
                continue;
            }
            List<Contingent> left = h.contingents().stream().filter(c -> {
                Lord l = state.lords().get(c.lord());
                Clan clan = state.clans().get(l.clan());
                return l.alive() && !clan.extinct() && clan.kingdom().equals(h.crown());
            }).toList();
            if (left.size() == h.contingents().size()) {
                continue;
            }
            if (left.isEmpty()) {
                scatter(state, h, tick);
                continue;
            }
            Host next = h.with(left);
            if (!next.has(h.marshal())) {
                next = next.led(left.stream().max(Comparator.comparingInt((Contingent c) -> state.lords().get(c.lord()).skills().martial())
                        .thenComparing(Contingent::lord)).orElseThrow().lord());
            }
            state.put(next);
        }
    }

    private void recall(WorldState state, War w, long tick) {
        for (Host h : hosts(state, w)) {
            scatter(state, h, tick);
        }
    }

    /** Everybody goes home at once, and with the host goes any battle it was to fight. */
    private void scatter(WorldState state, Host h, long tick) {
        disband(state, h, tick);
        for (Battle b : List.copyOf(state.battles().values())) {
            if (b.attacker() == h.id() || b.defender() == h.id()) {
                state.endBattle(b.id());
                Host other = state.hosts().get(b.attacker() == h.id() ? b.defender() : b.attacker());
                if (other != null) {
                    state.put(homeward(state, other, b.near(), tick));
                }
            }
        }
    }

    /** The lords of a host take to the road again on their own. */
    private void disband(WorldState state, Host h, long tick) {
        for (Contingent c : h.contingents()) {
            Lord l = state.lords().get(c.lord());
            if (l.alive() && !state.parties().containsKey(c.lord())) {
                int household = Wayfaring.size(state.clans().get(l.clan()));
                state.put(new Party(c.lord(), Math.min(household, 2 + c.troops().size() / 3), h.at(), List.of(), 0, tick + 12 + c.lord().value() * 5L % 24));
            }
        }
        state.disbandHost(h.id());
    }

    // ---- hours

    /**
     * Every hour: hosts gather, march, meet and fight.
     *
     * @param state world
     * @param tick now
     */
    public void hour(WorldState state, long tick) {
        int hour = (int) (tick % CampaignDate.HOURS_PER_DAY);
        for (Host h : List.copyOf(state.hosts().values())) {
            switch (h.stage()) {
                case GATHERING -> gather(state, h, tick);
                case MARCHING, HOMEWARD -> {
                    if (hour >= Wayfaring.DAWN && hour < Wayfaring.DUSK) {
                        march(state, h, tick);
                    }
                }
                case WAITING, FACING -> { }
            }
        }
        for (War w : List.copyOf(state.wars().values())) {
            if (w.open()) {
                meet(state, w, tick);
            }
        }
        for (Battle b : List.copyOf(state.battles().values())) {
            if (tick >= b.at()) {
                conclude(state, b, reckon(state, b), tick);
            }
        }
    }

    private void gather(WorldState state, Host h, long tick) {
        List<Contingent> now = new ArrayList<>();
        boolean all = true;
        for (Contingent c : h.contingents()) {
            Party p = state.parties().get(c.lord());
            if (c.arrived()) {
                now.add(c);
            } else if (p != null && !p.marching() && p.at().equals(h.at())) {
                state.disband(c.lord());
                now.add(c.joined());
            } else {
                all = false;
                now.add(c);
            }
        }
        Host next = h.with(now);
        boolean some = now.stream().anyMatch(Contingent::arrived);
        boolean led = now.stream().anyMatch(c -> c.arrived() && c.lord().equals(h.marshal()));
        if (!all && (tick < h.until() || !some || !led && tick < h.until() + 24)) {
            state.put(next);
            return;
        }
        // Whoever is late stays behind.
        List<Contingent> here = now.stream().filter(Contingent::arrived).toList();
        next = next.with(here);
        if (!led) {
            next = next.led(here.getFirst().lord());
        }
        War w = state.wars().get(KingdomPair.of(h.crown(), h.against()));
        Settlement[] ends = w == null || !w.open() ? null : nearest(state, w.attacker(), w.defender());
        if (ends == null) {
            disband(state, next, tick);
            return;
        }
        // Both make for the same place: one to take it, the other to keep it.
        SettlementId goal = ends[1].id();
        List<SettlementId> way = Wayfaring.route(map, next.at(), goal);
        next = next.moved(next.at(), way, 0);
        state.put(way.isEmpty() ? next.with(Host.Stage.WAITING, tick + WAIT) : next.with(Host.Stage.MARCHING, 0));
    }

    private void march(WorldState state, Host h, long tick) {
        double along = h.along() + PACE;
        double length = Wayfaring.length(Wayfaring.road(map, h.at(), h.route().getFirst()));
        if (along < length) {
            state.put(h.moved(h.at(), h.route(), along));
            return;
        }
        List<SettlementId> rest = h.route().subList(1, h.route().size());
        Host next = h.moved(h.route().getFirst(), rest, 0);
        if (!rest.isEmpty()) {
            state.put(next);
        } else if (h.stage() == Host.Stage.HOMEWARD) {
            disband(state, next, tick);
        } else {
            state.put(next.with(Host.Stage.WAITING, tick + WAIT));
        }
    }

    private void meet(WorldState state, War w, long tick) {
        Host a = null;
        Host d = null;
        for (Host h : hosts(state, w)) {
            if (h.stage() == Host.Stage.MARCHING || h.stage() == Host.Stage.WAITING) {
                if (h.crown().equals(w.attacker())) {
                    a = h;
                } else {
                    d = h;
                }
            }
        }
        if (a != null && d != null) {
            double[] p = position(state, map, a, 0);
            double[] q = position(state, map, d, 0);
            if (StrictMath.hypot(p[0] - q[0], p[1] - q[1]) < MEET) {
                face(state, a, d, p, q, tick);
                return;
            }
        }
        if (a != null && a.stage() == Host.Stage.WAITING && tick >= a.until() && state.hosts().values().stream().noneMatch(h -> h.crown().equals(w.defender()) && h.stage() == Host.Stage.MARCHING)) {
            plunder(state, w, a, tick);
        } else if (d != null && a == null && d.stage() == Host.Stage.WAITING && tick >= d.until() + 48 && hosts(state, w).size() == 1) {
            // The enemy never came.
            state.put(homeward(state, d, d.at(), tick));
            state.put(w.scored(false, state.day() + 6));
        }
    }

    private void face(WorldState state, Host a, Host d, double[] p, double[] q, long tick) {
        SettlementId near = d.stage() == Host.Stage.WAITING ? d.at() : a.goal();
        // The attacker comes up the road; with both at the gates, out of the country it came from.
        double fx = q[0] - p[0];
        double fz = q[1] - p[1];
        if (StrictMath.hypot(fx, fz) < 60) {
            SettlementSite from = map.site(a.at().equals(near) ? home(state, a) : a.at());
            fx = map.site(near).x() - from.x();
            fz = map.site(near).z() - from.z();
        }
        double n = Math.max(1, StrictMath.hypot(fx, fz));
        fx = n <= 1 ? 1 : fx / n;
        fz = n <= 1 ? 0 : fz / n;
        int[] field = Fields.find(map, (p[0] + q[0]) / 2 - fx * 160, (p[1] + q[1]) / 2 - fz * 160);
        long at = tick + FACING;
        while (at % CampaignDate.HOURS_PER_DAY < EARLIEST || at % CampaignDate.HOURS_PER_DAY > LATEST) {
            at++;
        }
        state.put(a.with(Host.Stage.FACING, at));
        state.put(d.with(Host.Stage.FACING, at));
        state.put(new Battle(state.nextBattle(), a.id(), d.id(), field[0], field[1], fx, fz, near, at));
    }

    private SettlementId home(WorldState state, Host h) {
        return state.holdings(h.crown()).stream().map(Settlement::id).min(Comparator.comparingDouble((SettlementId s) ->
                StrictMath.hypot(map.site(s).x() - map.site(h.at()).x(), map.site(s).z() - map.site(h.at()).z())).thenComparing(Comparator.naturalOrder())).orElse(h.at());
    }

    private void plunder(WorldState state, War w, Host a, long tick) {
        Settlement s = state.settlements().get(a.at());
        if (!s.ruined() && state.kingdomOf(s).equals(w.defender())) {
            state.put(s.withSafer(-18));
            Clan owner = state.clans().get(s.owner());
            Kingdom to = state.kingdoms().get(a.crown());
            long loot = owner.treasury() / 6;
            state.put(owner.withTreasury(owner.treasury() - loot));
            state.put(to.withTreasury(to.treasury() + loot));
            record(state, ChronicleKind.LAND_PLUNDERED, name(state, a.crown()), s.name());
        }
        state.put(homeward(state, a, a.at(), tick));
        state.put(w.scored(true, state.day() + 6));
    }

    /** To the nearest holding of their own, or to the one after it if the battle was at their doorstep. */
    private Host homeward(WorldState state, Host h, SettlementId from, long tick) {
        List<SettlementId> way = state.holdings(h.crown()).stream().map(Settlement::id).filter(s -> !s.equals(from))
                .sorted(Comparator.comparingDouble((SettlementId s) -> StrictMath.hypot(map.site(s).x() - map.site(from).x(), map.site(s).z() - map.site(from).z()))
                        .thenComparing(Comparator.naturalOrder()))
                .map(s -> Wayfaring.route(map, from, s)).filter(r -> !r.isEmpty()).findFirst().orElseGet(() -> List.of(neighbour(from)));
        return h.moved(from, way, 0).with(Host.Stage.HOMEWARD, tick);
    }

    private SettlementId neighbour(SettlementId s) {
        return map.roads().stream().filter(r -> r.from().equals(s) || r.to().equals(s)).map(r -> r.from().equals(s) ? r.to() : r.from())
                .min(Comparator.naturalOrder()).orElseThrow();
    }

    // ---- battles

    /**
     * Puts a battle off, because somebody is there to fight it.
     *
     * @param state world
     * @param battle which
     * @param until strategic tick up to which nobody else decides it
     * @return whether there is such a battle
     */
    public boolean hold(WorldState state, int battle, long until) {
        Battle b = state.battles().get(battle);
        if (b == null) {
            return false;
        }
        state.put(b.at(Math.max(b.at(), until)));
        return true;
    }

    /**
     * Ends a battle the way it went in the world.
     *
     * @param state world
     * @param battle which
     * @param toll how it ended
     * @param tick now
     * @return whether there was such a battle
     */
    public boolean conclude(WorldState state, int battle, Toll toll, long tick) {
        Battle b = state.battles().get(battle);
        if (b == null) {
            return false;
        }
        conclude(state, b, toll, tick);
        return true;
    }

    /**
     * @param state world
     * @param h a host
     * @return what it brings to a battle
     */
    public static Resolver.Side side(StateView state, Host h) {
        return new Resolver.Side(h.troops(), state.kingdoms().get(h.crown()).culture(), state.lords().get(h.marshal()).skills().martial());
    }

    private Toll reckon(WorldState state, Battle b) {
        SplittableRandom rng = streams.stream("war/battle", b.id());
        Resolver.Result r = resolver.fight(side(state, state.hosts().get(b.attacker())), side(state, state.hosts().get(b.defender())), rng);
        return new Toll(r.firstWon(), r.firstDead(), r.secondDead());
    }

    private void conclude(WorldState state, Battle b, Toll toll, long tick) {
        Host a = state.hosts().get(b.attacker());
        Host d = state.hosts().get(b.defender());
        int came = a.troops().size();
        int met = d.troops().size();
        Host[] left = {bleed(state, a, toll.attackerDead()), bleed(state, d, toll.defenderDead())};
        Host winner = toll.attackerWon() ? left[0] : left[1];
        Host loser = toll.attackerWon() ? left[1] : left[0];
        int deadA = came - left[0].troops().size();
        int deadD = met - left[1].troops().size();
        state.endBattle(b.id());
        state.remember(new Aftermath(b.id(), state.day(), b.near(), winner.crown(), loser.crown(), winner.marshal(), loser.marshal(), toll.attackerWon() ? came : met,
                toll.attackerWon() ? met : came, toll.attackerWon() ? deadA : deadD, toll.attackerWon() ? deadD : deadA));
        record(state, ChronicleKind.BATTLE_WON, name(state, winner.crown()), state.lords().get(winner.marshal()).name(), name(state, loser.crown()),
                state.settlements().get(b.near()).name(), Integer.toString(deadA + deadD));
        for (Contingent c : winner.contingents()) {
            fame(state, c.lord(), c.lord().equals(winner.marshal()) ? 25 : 10);
        }
        fame(state, loser.marshal(), -12);
        state.put(homeward(state, winner, b.near(), tick));
        state.put(homeward(state, loser, b.near(), tick));
        War w = state.wars().get(KingdomPair.of(a.crown(), d.crown()));
        if (w != null) {
            state.put(w.scored(winner.crown().equals(w.attacker()), state.day() + 5 + streams.stream("war/pause", b.id()).nextInt(5)));
        }
        state.changeRelation(KingdomPair.of(a.crown(), d.crown()), -4);
    }

    private static void fame(WorldState state, LordId lord, int renown) {
        Clan c = state.clans().get(state.lords().get(lord).clan());
        if (!c.extinct()) {
            state.put(c.withRenown(c.renown() + renown));
        }
    }

    /** Takes the dead out of the contingents, from each in proportion, and out of the villages they came from. */
    private static Host bleed(WorldState state, Host h, Roster dead) {
        List<Contingent> next = new ArrayList<>();
        Roster open = dead;
        Roster rest = h.troops();
        for (Contingent c : h.contingents()) {
            EnumMap<TroopKind, Integer> lost = new EnumMap<>(TroopKind.class);
            for (Map.Entry<TroopKind, Integer> e : c.troops().men().entrySet()) {
                int of = rest.of(e.getKey());
                lost.put(e.getKey(), Math.min(e.getValue(), of == 0 ? 0 : (int) Math.round(open.of(e.getKey()) * (e.getValue() / (double) of))));
            }
            Roster r = new Roster(lost);
            open = open.minus(r);
            rest = rest.minus(c.troops());
            next.add(c.with(c.troops().minus(r)));
            // Most who are called up are younger children without land, whom the villages can spare; one in five is not.
            mourn(state, state.lords().get(c.lord()).clan(), r.of(TroopKind.LEVY) / 5);
        }
        return h.with(next);
    }

    private static void mourn(WorldState state, ClanId clan, int dead) {
        List<Settlement> land = state.holdings(clan);
        for (int i = 0; i < land.size() && dead > 0; i++) {
            Settlement s = land.get(i);
            int of = Math.min(dead, i == land.size() - 1 ? dead : (dead + land.size() - i - 1) / (land.size() - i));
            state.put(s.withFewer(of));
            dead -= of;
        }
    }

    // ---- where they are

    /**
     * Where a host is.
     *
     * @param state world
     * @param map continent
     * @param h host
     * @param further blocks beyond where it was at the last strategic hour
     * @return blocks: x, z and heading x, z
     */
    public static double[] position(StateView state, ContinentMap map, Host h, double further) {
        if (h.stage() == Host.Stage.FACING) {
            for (Battle b : state.battles().values()) {
                if (b.attacker() == h.id() || b.defender() == h.id()) {
                    double way = b.attacks(h.id()) ? 1 : -1;
                    return new double[] {b.x() - b.faceX() * way * 40, b.z() - b.faceZ() * way * 40, b.faceX() * way, b.faceZ() * way};
                }
            }
        }
        return Wayfaring.position(map, h.at(), h.route(), h.along() + further);
    }

    private static String name(WorldState state, KingdomId k) {
        return state.kingdoms().get(k).name();
    }

    private static void record(WorldState state, ChronicleKind kind, String... args) {
        state.record(new ChronicleEntry(state.day(), kind, List.of(args)));
    }
}
