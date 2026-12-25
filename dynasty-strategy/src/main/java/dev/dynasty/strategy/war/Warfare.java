package dev.dynasty.strategy.war;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.TroopKind;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.diplomacy.Envoy;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.diplomacy.Statecraft;
import dev.dynasty.strategy.diplomacy.Treaty;
import dev.dynasty.strategy.holding.Law;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.magic.Arcana;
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
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Crowns that fall out raise their hosts. Whoever leads marches on the nearest holding of the enemy, the other to where
 * the blow will fall; where they meet they draw up, and fight on the next day that is long enough. If the invader wins,
 * it takes the place: a village at once, a castle or a town after a {@linkplain Sieges siege}. If it loses, the war is
 * carried into its own land. It ends when both have had enough, and what has been taken stays taken.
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
    /** Days before a crown calls its lords against vassals who left it: time for the new one to see to its walls. */
    private static final int RECKONING = 10;
    private static final int WAIT = 26;
    private static final double MEET = 420;
    private static final int MOST_LORDS = 6;
    /** People below which a host will not go on after a victory. */
    private static final int SPENT = 36;
    /** Days after which a war ends, whatever anybody thinks. */
    private static final int LONGEST = 75;
    private static final int MOST_PRESSED = 70;
    private static final double REACH = 4000;
    /** Days two crowns leave each other alone after a war. */
    public static final int TRUCE = 24;
    /** What it is worth to whoever is ahead that the other one pays. */
    private static final double SWEETENED = 0.3;
    /** What a crown that is played would do of its own accord. */
    private static final double NEVER = -99;
    /** Score from which on the loser pays tribute. */
    private static final int CRUSHING = 4;
    /** Hours of the day at which battles begin. */
    private static final int EARLIEST = 8;
    private static final int LATEST = 15;

    private final ContinentMap map;
    private final RandomStreams streams;
    private final GameContent content;
    private final Resolver resolver;
    private final Statecraft statecraft;
    private final Map<String, Law> laws;
    private final Arcana arcana;
    private final Sieges sieges;

    /**
     * @param content content
     * @param map continent
     * @param streams campaign randomness
     * @param statecraft how crowns decide
     * @param laws laws of realms, by id
     * @param arcana wards that keep hosts out of barns
     */
    public Warfare(GameContent content, ContinentMap map, RandomStreams streams, Statecraft statecraft, Map<String, Law> laws, Arcana arcana) {
        this.laws = laws;
        this.arcana = arcana;
        this.content = content;
        this.map = map;
        this.streams = streams;
        this.resolver = new Resolver(Strengths.loadBundled());
        this.statecraft = statecraft;
        this.sieges = new Sieges(content, map, streams, resolver, this);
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
        sieges.day(state, tick);
        for (KingdomPair p : List.copyOf(state.wars().keySet())) {
            // Read afresh: when a war ends, those of the allies end with it.
            War w = state.wars().get(p);
            if (w == null) {
                continue;
            }
            if (state.kingdoms().get(p.a()).fallen() || state.kingdoms().get(p.b()).fallen()) {
                recall(state, w, tick);
                state.end(p);
            } else if (!w.open()) {
                if (state.day() >= w.truce()) {
                    state.end(p);
                }
            } else if (state.day() - w.begun() > LONGEST || tired(state, w)) {
                KingdomId played = state.isPlayed(w.attacker()) ? w.attacker() : state.isPlayed(w.defender()) ? w.defender() : null;
                if (played == null || w.cause() == Cause.ALLIANCE) {
                    peace(state, w, tick);
                } else if (state.envoys().stream().noneMatch(e -> e.from().equals(w.other(played)) && e.to().equals(played))) {
                    // Whoever plays makes their own peace.
                    state.send(new Envoy(w.other(played), played, Proposal.PEACE, state.day() + Envoy.PATIENCE));
                }
            } else if (hosts(state, w).isEmpty()) {
                if (state.day() >= w.next()) {
                    raise(state, w, tick);
                }
            } else {
                relieve(state, w, tick);
            }
        }
        quarrel(state);
    }

    /** Both have to want it, but whoever is behind can sweeten it. */
    private boolean tired(WorldState state, War w) {
        if (state.day() - w.begun() < 6 || w.cause() == Cause.ALLIANCE || state.battles().values().stream().anyMatch(b -> w.involves(state.hosts().get(b.attacker()).crown())
                && w.involves(state.hosts().get(b.defender()).crown()))) {
            return false;
        }
        double a = state.isPlayed(w.attacker()) ? 0 : statecraft.weigh(state, w.attacker(), w.defender(), Proposal.PEACE).utility();
        double d = state.isPlayed(w.defender()) ? 0 : statecraft.weigh(state, w.defender(), w.attacker(), Proposal.PEACE).utility();
        int score = w.score(w.attacker());
        // Only the other side matters where one is played; it still has to be ready to pay for it.
        return a + (score > 0 ? SWEETENED : 0) >= 0 && d + (score < 0 ? SWEETENED : 0) >= 0 && streams.stream("war/peace/" + w.pair().a().value() + "/" + w.pair().b().value(), state.day()).nextInt(3) == 0;
    }

    private void quarrel(WorldState state) {
        SplittableRandom rng = streams.stream("war/quarrel", state.day());
        long open = state.wars().values().stream().filter(w -> w.open() && w.cause() != Cause.ALLIANCE).count();
        boolean first = state.wars().isEmpty() && state.aftermaths().isEmpty();
        if (first && state.day() < FIRST) {
            return;
        }
        KingdomPair chosen = null;
        KingdomId attacker = null;
        double worst = Double.MAX_VALUE;
        for (KingdomPair p : statecraft.borders(state)) {
            // Drawn for everybody, so that one quarrel never decides another.
            double dice = rng.nextDouble();
            boolean turn = rng.nextBoolean();
            if (state.wars().containsKey(p) || busy(state, p.a()) || busy(state, p.b())) {
                continue;
            }
            if (first) {
                double a = state.isPlayed(p.a()) ? NEVER : Statecraft.temper(state, p.a());
                double b = state.isPlayed(p.b()) ? NEVER : Statecraft.temper(state, p.b());
                boolean home = state.kingdoms().get(p.a()).culture().equals(HOME) || state.kingdoms().get(p.b()).culture().equals(HOME);
                double score = state.relations().getOrDefault(p, 0.0) - (home ? 1000 : 0);
                if (score < worst) {
                    worst = score;
                    chosen = p;
                    attacker = a > b || a == b && turn ? p.a() : p.b();
                }
            } else if (chosen == null && open < Math.max(1, state.standingKingdoms().size() / 3)) {
                double a = state.isPlayed(p.a()) ? NEVER : statecraft.weigh(state, p.a(), p.b(), Proposal.WAR).utility();
                double b = state.isPlayed(p.b()) ? NEVER : statecraft.weigh(state, p.b(), p.a(), Proposal.WAR).utility();
                double will = Math.max(a, b);
                if (will > -0.6 && dice < 0.004 + Math.max(0, will + 0.6) * 0.05) {
                    chosen = p;
                    attacker = a > b || a == b && turn ? p.a() : p.b();
                }
            }
        }
        if (chosen != null) {
            declare(state, chosen, attacker);
        }
    }

    private void declare(WorldState state, KingdomPair pair, KingdomId attacker) {
        Cause cause = statecraft.cause(state, attacker, pair.a().equals(attacker) ? pair.b() : pair.a());
        War w = begin(state, pair, attacker, cause, 1);
        record(state, ChronicleKind.WAR_DECLARED, name(state, attacker), name(state, w.defender()));
        for (Treaty t : List.copyOf(state.treaties())) {
            if (t.pair().equals(pair)) {
                if (t.kind() == Treaty.Kind.PACT || t.kind() == Treaty.Kind.ALLIANCE) {
                    // Everybody hears of a broken seal.
                    for (Kingdom k : state.standingKingdoms()) {
                        if (!k.id().equals(attacker)) {
                            state.changeRelation(KingdomPair.of(k.id(), attacker), -8);
                        }
                    }
                }
                state.tear(t);
            }
        }
        for (Treaty t : List.copyOf(state.treaties())) {
            KingdomId ally = t.binds(w.defender()) ? t.other(w.defender()) : null;
            if (ally == null || t.kind() != Treaty.Kind.ALLIANCE || ally.equals(attacker) || nearest(state, ally, attacker) == null) {
                continue;
            }
            KingdomPair with = KingdomPair.of(ally, attacker);
            if (!state.wars().containsKey(with) || !state.wars().get(with).open()) {
                begin(state, with, ally, Cause.ALLIANCE, 3);
                record(state, ChronicleKind.ALLY_JOINED, name(state, ally), name(state, w.defender()), name(state, attacker));
            }
        }
    }

    private static War begin(WorldState state, KingdomPair pair, KingdomId attacker, Cause cause, int wait) {
        War w = new War(pair, attacker, state.day(), 0, 0, state.day() + wait, -1, cause, attacker, 0, 0);
        state.put(w);
        state.changeRelation(pair, -15);
        return w;
    }

    /**
     * A crown takes up arms against another.
     *
     * @param state world
     * @param attacker who
     * @param defender against whom
     * @return whether it did; not if either is at war or there is a truce
     */
    public boolean declare(WorldState state, KingdomId attacker, KingdomId defender) {
        KingdomPair p = KingdomPair.of(attacker, defender);
        if (busy(state, attacker) || busy(state, defender) || state.wars().containsKey(p) || nearest(state, attacker, defender) == null) {
            return false;
        }
        declare(state, p, attacker);
        return true;
    }

    /**
     * Two crowns lay down their arms.
     *
     * @param state world
     * @param pair who
     * @param tick now
     * @return whether there was a war to end, and no battle about to be fought in it
     */
    public boolean settle(WorldState state, KingdomPair pair, long tick) {
        War w = state.wars().get(pair);
        if (w == null || !w.open() || state.battles().values().stream().anyMatch(b -> w.involves(state.hosts().get(b.attacker()).crown()) && w.involves(state.hosts().get(b.defender()).crown()))) {
            return false;
        }
        peace(state, w, tick);
        return true;
    }

    /**
     * Lets a crown fall out with the neighbour it likes least, truce or no truce.
     *
     * @param state world
     * @param crown a kingdom
     * @return whether it did; not if it is at war already or has no neighbour with time for one
     */
    public boolean provoke(WorldState state, KingdomId crown) {
        if (busy(state, crown) || state.isPlayed(crown)) {
            return false;
        }
        KingdomId other = statecraft.around(state, crown).stream().filter(k -> !busy(state, k)).findFirst().orElse(null);
        if (other == null) {
            return false;
        }
        declare(state, KingdomPair.of(crown, other), Statecraft.temper(state, crown) > Statecraft.temper(state, other) ? crown : other);
        return true;
    }

    /**
     * A crown takes up arms against vassals who have left it, whatever else it is doing.
     *
     * @param state world
     * @param crown the crown they left
     * @param rebels their new realm
     */
    public void rebellion(WorldState state, KingdomId crown, KingdomId rebels) {
        begin(state, KingdomPair.of(crown, rebels), crown, Cause.REBELLION, RECKONING);
        record(state, ChronicleKind.WAR_DECLARED, name(state, crown), name(state, rebels));
    }

    /**
     * A war is over because one side has bent the knee, or is gone.
     *
     * @param state world
     * @param gone realm that is no more
     * @param tick now
     */
    public void bury(WorldState state, KingdomId gone, long tick) {
        for (War o : List.copyOf(state.wars().values())) {
            if (o.involves(gone)) {
                recall(state, o, tick);
                state.end(o.pair());
            }
        }
    }

    private static boolean busy(WorldState state, KingdomId k) {
        return state.wars().values().stream().anyMatch(w -> w.open() && w.involves(k));
    }

    private void peace(WorldState state, War w, long tick) {
        int score = w.score(w.attacker());
        KingdomId winner = score > 0 ? w.attacker() : w.defender();
        KingdomId loser = w.other(winner);
        if (score != 0 && w.cause() != Cause.ALLIANCE) {
            // Whoever sues for peace pays for it: at once after a small defeat, for a season after a great one.
            Kingdom from = state.kingdoms().get(loser);
            Kingdom to = state.kingdoms().get(winner);
            if (Math.abs(score) >= CRUSHING) {
                tribute(state, loser, winner);
            } else {
                long price = from.treasury() / 8;
                state.put(from.withTreasury(from.treasury() - price));
                state.put(to.withTreasury(to.treasury() + price));
            }
        }
        recall(state, w, tick);
        state.put(w.ended(state.day() + TRUCE));
        state.changeRelation(w.pair(), 18);
        record(state, ChronicleKind.TRUCE_MADE, name(state, winner), name(state, loser));
        if (w.cause() != Cause.ALLIANCE) {
            for (War o : List.copyOf(state.wars().values())) {
                if (o.open() && o.cause() == Cause.ALLIANCE && o.involves(w.attacker()) && !o.involves(w.defender())) {
                    recall(state, o, tick);
                    state.put(o.ended(state.day() + TRUCE));
                    record(state, ChronicleKind.TRUCE_MADE, name(state, o.attacker()), name(state, o.defender()));
                }
            }
        }
    }

    /** A crown pays to be left alone. */
    static void tribute(WorldState state, KingdomId payer, KingdomId paid) {
        long pence = Math.max(4, state.kingdoms().get(payer).treasury() / 260);
        state.seal(new Treaty(KingdomPair.of(payer, paid), Treaty.Kind.TRIBUTE, state.day(), state.day() + 56, payer, pence));
        record(state, ChronicleKind.TRIBUTE_AGREED, name(state, payer), name(state, paid));
    }

    // ---- hosts

    static List<Host> hosts(WorldState state, War w) {
        return state.hosts().values().stream().filter(h -> !h.garrison() && w.involves(h.crown()) && w.involves(h.against())).toList();
    }

    private void raise(WorldState state, War w, long tick) {
        Settlement[] ends = nearest(state, w.lead(), w.invaded());
        if (ends == null) {
            return;
        }
        Host a = call(state, w.lead(), w.invaded(), ends[0], tick);
        if (a == null) {
            state.put(w.later(state.day() + 5));
            return;
        }
        Host b = call(state, w.invaded(), w.lead(), ends[1], tick);
        a = swell(state, a, b == null ? 0 : b.called().size());
        state.put(a);
        if (b != null) {
            b = swell(state, b, a.called().size());
            state.put(b);
        }
        for (Host h : b == null ? List.of(a) : List.of(a, b)) {
            record(state, ChronicleKind.HOST_RAISED, name(state, h.crown()), state.lords().get(h.marshal()).name(), name(state, h.against()));
        }
    }

    /** One more try to save a place whose siege has lasted a day. */
    private void relieve(WorldState state, War w, long tick) {
        for (Siege g : List.copyOf(state.sieges().values())) {
            Host by = state.hosts().get(g.host());
            if (!w.involves(by.crown()) || !w.involves(by.against()) || (tick - g.begun()) / CampaignDate.HOURS_PER_DAY != 1 || hosts(state, w).size() > 1) {
                continue;
            }
            Settlement rally = state.holdings(by.against()).stream().filter(s -> !s.id().equals(g.at()) && !Wayfaring.route(map, s.id(), g.at()).isEmpty())
                    .min(Comparator.comparingDouble((Settlement s) -> far(s.id(), g.at())).thenComparing(Settlement::id)).orElse(null);
            Host h = rally == null ? null : call(state, by.against(), by.crown(), rally, tick);
            if (h != null) {
                h = swell(state, h, by.troops().size());
                if (h.called().size() * 10 >= by.troops().size() * 6) {
                    state.put(h);
                    record(state, ChronicleKind.HOST_RAISED, name(state, h.crown()), state.lords().get(h.marshal()).name(), name(state, h.against()));
                }
            }
        }
    }

    private double far(SettlementId a, SettlementId b) {
        return StrictMath.hypot(map.site(a).x() - map.site(b).x(), map.site(a).z() - map.site(b).z());
    }

    /** The two holdings, one of each crown, that lie closest together. */
    private Settlement[] nearest(WorldState state, KingdomId one, KingdomId two) {
        Settlement[] best = null;
        double least = Double.MAX_VALUE;
        for (Settlement a : state.holdings(one)) {
            for (Settlement b : state.holdings(two)) {
                SettlementSite s = map.site(a.id());
                SettlementSite t = map.site(b.id());
                // A castle is worth a longer road than a village.
                double d = StrictMath.hypot(s.x() - t.x(), s.z() - t.z()) * (b.type() == SettlementType.VILLAGE ? 1.2 : 1);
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
            if (!state.clans().get(l.clan()).kingdom().equals(crown) || state.isCalled(p.leader())) {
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
        List<LordId> called = answers.stream().limit(followers(state, crown)).map(Answer::lord).toList();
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

    /** The greater a realm, the more of its lords have reasons to stay at home. */
    private static int followers(WorldState state, KingdomId crown) {
        return Math.clamp(Math.round(MOST_LORDS - Math.max(0, state.share(crown) - Statecraft.GREAT) * 14), 3, MOST_LORDS);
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
        double law = state.laws(clan.kingdom()).values().stream().mapToDouble(l -> laws.get(l).levy()).reduce(1, (x, y) -> x * y);
        int folk = (int) Math.round(Math.clamp(10 + militia * 2L / 5, 10, 44) * law);
        return Roster.share(trained, household + (ruler ? 12 : 0)).plus(Roster.share(called, folk));
    }

    private void bury(WorldState state, long tick) {
        for (int id : state.hosts().values().stream().map(Host::id).toList()) {
            // Read afresh: an enemy who scattered this very night has already sent this host home.
            Host h = state.hosts().get(id);
            if (h == null) {
                continue;
            }
            if (h.garrison()) {
                sieges.command(state, h);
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

    void recall(WorldState state, War w, long tick) {
        for (Host h : hosts(state, w)) {
            scatter(state, h, tick);
        }
    }

    /** Everybody goes home at once, and with the host goes any battle or siege it was busy with. */
    private void scatter(WorldState state, Host h, long tick) {
        sieges.abandon(state, h);
        disband(state, h, tick);
        for (Battle b : List.copyOf(state.battles().values())) {
            if (b.attacker() == h.id() || b.defender() == h.id()) {
                state.endBattle(b.id());
                Host other = state.hosts().get(b.attacker() == h.id() ? b.defender() : b.attacker());
                if (other != null && other.garrison()) {
                    state.disbandHost(other.id());
                } else if (other != null) {
                    sieges.abandon(state, other);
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
                case WAITING, FACING, BESIEGING -> { }
            }
        }
        sieges.hour(state, tick);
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
        Settlement[] ends = w == null || !w.open() ? null : nearest(state, w.lead(), w.invaded());
        if (ends == null) {
            disband(state, next, tick);
            return;
        }
        // Both make for the same place: one to take it, the other to keep it.
        SettlementId goal = state.sieges().values().stream().filter(g -> state.hosts().get(g.host()).crown().equals(h.against())
                && state.hosts().get(g.host()).against().equals(h.crown())).map(Siege::at).findFirst().orElse(ends[1].id());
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
            if (h.stage() == Host.Stage.MARCHING || h.stage() == Host.Stage.WAITING || h.stage() == Host.Stage.BESIEGING) {
                if (h.crown().equals(w.lead())) {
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
        if (a != null && a.stage() == Host.Stage.WAITING && tick >= a.until() && state.hosts().values().stream().noneMatch(h -> !h.garrison() && h.crown().equals(w.invaded()) && h.against().equals(w.lead()) && h.stage() == Host.Stage.MARCHING)) {
            press(state, w, a, tick);
        } else if (d != null && a == null && d.stage() == Host.Stage.WAITING && tick >= d.until() + 48 && hosts(state, w).size() == 1) {
            // The enemy never came.
            state.put(homeward(state, d, d.at(), tick));
            state.put(w.scored(w.invaded(), state.day() + 6));
        }
    }

    /** Nobody is left to stop them: a village opens its gates, everything else is besieged, and who is too weak for that takes what they can carry. */
    private void press(WorldState state, War w, Host a, long tick) {
        Settlement s = state.settlements().get(a.at());
        if (s.ruined() || !state.kingdomOf(s).equals(w.invaded()) || state.sieges().containsKey(s.id())) {
            state.put(homeward(state, a, a.at(), tick));
            state.put(w.later(state.day() + 5));
        } else if (s.type() == SettlementType.VILLAGE && a.troops().size() >= SPENT) {
            state.put(w.later(state.day() + 6));
            sieges.capture(state, a, s, false, tick);
        } else if (s.type() != SettlementType.VILLAGE && sieges.dares(state, a, s)) {
            sieges.lay(state, a, s, tick);
        } else {
            plunder(state, w, a, tick);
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
        state.put(new Battle(state.nextBattle(), a.id(), d.id(), field[0], field[1], fx, fz, near, at, false));
    }

    private SettlementId home(WorldState state, Host h) {
        return state.holdings(h.crown()).stream().map(Settlement::id).min(Comparator.comparingDouble((SettlementId s) ->
                StrictMath.hypot(map.site(s).x() - map.site(h.at()).x(), map.site(s).z() - map.site(h.at()).z())).thenComparing(Comparator.naturalOrder())).orElse(h.at());
    }

    private void plunder(WorldState state, War w, Host a, long tick) {
        Settlement s = state.settlements().get(a.at());
        if (!s.ruined() && state.kingdomOf(s).equals(w.invaded()) && !arcana.isWarded(state, s.id())) {
            state.put(s.withSafer(-18));
            Clan owner = state.clans().get(s.owner());
            Kingdom to = state.kingdoms().get(a.crown());
            long loot = owner.treasury() / 6;
            state.put(owner.withTreasury(owner.treasury() - loot));
            state.put(to.withTreasury(to.treasury() + loot));
            record(state, ChronicleKind.LAND_PLUNDERED, name(state, a.crown()), s.name());
        }
        state.put(homeward(state, a, a.at(), tick));
        state.put(w.scored(a.crown(), state.day() + 6));
    }

    /** To the nearest holding of their own, or to the one after it if the battle was at their doorstep. */
    Host homeward(WorldState state, Host h, SettlementId from, long tick) {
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

    /** @return who sits before which walls */
    public Sieges sieges() {
        return sieges;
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
        if (b.assault()) {
            return sieges.reckon(state, b);
        }
        SplittableRandom rng = streams.stream("war/battle", b.id());
        Resolver.Result r = resolver.fight(side(state, state.hosts().get(b.attacker())), side(state, state.hosts().get(b.defender())), rng);
        return new Toll(r.firstWon(), r.firstDead(), r.secondDead());
    }

    private void conclude(WorldState state, Battle b, Toll toll, long tick) {
        if (b.assault()) {
            sieges.conclude(state, b, toll, tick);
            return;
        }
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
                toll.attackerWon() ? met : came, toll.attackerWon() ? deadA : deadD, toll.attackerWon() ? deadD : deadA, false));
        record(state, ChronicleKind.BATTLE_WON, name(state, winner.crown()), state.lords().get(winner.marshal()).name(), name(state, loser.crown()),
                state.settlements().get(b.near()).name(), Integer.toString(deadA + deadD));
        for (Contingent c : winner.contingents()) {
            fame(state, c.lord(), c.lord().equals(winner.marshal()) ? 25 : 10);
        }
        fame(state, loser.marshal(), -12);
        weary(state, winner.crown(), 0.08);
        weary(state, loser.crown(), 0.16);
        state.changeRelation(KingdomPair.of(a.crown(), d.crown()), -4);
        sieges.abandon(state, loser);
        state.put(homeward(state, loser, b.near(), tick));
        War w = state.wars().get(KingdomPair.of(a.crown(), d.crown()));
        boolean invading = w != null && w.open() && winner.crown().equals(w.lead());
        if (w != null) {
            w = w.scored(winner.crown(), state.day() + 5 + streams.stream("war/pause", b.id()).nextInt(5));
            state.put(w);
        }
        if (state.sieges().values().stream().anyMatch(g -> g.host() == winner.id())) {
            state.put(winner.with(Host.Stage.BESIEGING, tick));
        } else if (invading && winner.troops().size() >= SPENT) {
            Host on = winner.moved(b.near(), List.of(), 0);
            state.put(on);
            press(state, w, on, tick);
        } else {
            state.put(homeward(state, winner, b.near(), tick));
        }
    }

    static void weary(WorldState state, KingdomId k, double by) {
        state.tire(k, state.weariness().getOrDefault(k, 0.0) + by);
    }

    static void fame(WorldState state, LordId lord, int renown) {
        Clan c = state.clans().get(state.lords().get(lord).clan());
        if (!c.extinct()) {
            state.put(c.withRenown(c.renown() + renown));
        }
    }

    /** Takes the dead out of the contingents, from each in proportion, and out of the villages they came from. */
    static Host bleed(WorldState state, Host h, Roster dead) {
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
        if (h.stage() == Host.Stage.BESIEGING) {
            double[] f = Sieges.front(map, h.at());
            int out = map.site(h.at()).type().radius() + Sieges.CAMP;
            return new double[] {map.site(h.at()).x() - f[0] * out, map.site(h.at()).z() - f[1] * out, f[0], f[1]};
        }
        return Wayfaring.position(map, h.at(), h.route(), h.along() + further);
    }

    static String name(WorldState state, KingdomId k) {
        return state.kingdoms().get(k).name();
    }

    static void record(WorldState state, ChronicleKind kind, String... args) {
        state.record(new ChronicleEntry(state.day(), kind, List.of(args)));
    }
}
