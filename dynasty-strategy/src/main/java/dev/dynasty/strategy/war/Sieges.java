package dev.dynasty.strategy.war;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.TroopKind;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Houses;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Hosts before walls. First they build: tents, ladders, a ram, a tower, and at last trebuchets, which batter one stretch
 * of the wall until it falls. Meanwhile those inside eat what they have. Then either the ladders go up or hunger opens
 * the gate, unless somebody comes to the rescue. What has been broken stays broken until the owner has paid the masons.
 */
public final class Sieges {
    /** Blocks from the edge of a place to the middle of the besiegers' camp. */
    public static final int CAMP = 62;
    /** What a soldier behind battlements is worth, compared with one in the field; as measured in assaults fought soldier by soldier. */
    static final double CASTLE = 1.25;
    static final double TOWN = 1.18;
    /** What is left of that advantage where the wall has come down. */
    static final double BREACHED = 0.7;

    private static final double WORKS = 1 / 32.0;
    private static final double BATTER = 1 / 40.0;
    /** Days a garrison holds out with nothing to eat. */
    private static final double STARVING = 2;
    /** Odds at which a marshal sends people up the ladders, and those at which they do it because there is nothing left to wait for. */
    private static final double GOOD = 0.62;
    private static final int LEFT_BEHIND = 12;
    private static final int EARLIEST = 7;
    private static final int LATEST = 14;
    /** What masons cost a day, and how many days they need. */
    private static final int MASONS = 45;
    private static final double MENDED = 0.09;

    private final GameContent content;
    private final ContinentMap map;
    private final RandomStreams streams;
    private final Resolver resolver;
    private final Warfare warfare;

    Sieges(GameContent content, ContinentMap map, RandomStreams streams, Resolver resolver, Warfare warfare) {
        this.content = content;
        this.map = map;
        this.streams = streams;
        this.resolver = resolver;
        this.warfare = warfare;
    }

    /**
     * From where a place is besieged, as far as the continent knows: from where its first road comes in.
     *
     * @param map continent
     * @param at the place
     * @return unit vector from the camp to the place
     */
    public static double[] front(ContinentMap map, SettlementId at) {
        SettlementSite s = map.site(at);
        for (Road r : map.roads()) {
            if (r.from().equals(at) || r.to().equals(at)) {
                SettlementSite o = map.site(r.from().equals(at) ? r.to() : r.from());
                double x = s.x() - o.x();
                double z = s.z() - o.z();
                double n = Math.max(1, StrictMath.hypot(x, z));
                return new double[] {x / n, z / n};
            }
        }
        return new double[] {1, 0};
    }

    // ---- inside

    /** Whoever has the most right to it commands: the oldest of the house that holds the place, else the crown's own. */
    private LordId castellan(WorldState state, Settlement s) {
        Comparator<Lord> order = Comparator.comparing((Lord l) -> state.isCalled(l.id())).thenComparing(l -> state.parties().containsKey(l.id()))
                .thenComparingLong(Lord::birthDay).thenComparing(Lord::id);
        return state.members(s.owner()).stream().filter(l -> l.alive() && l.ageOn(state.day()) >= Lord.ADULT).min(order).map(Lord::id)
                .orElse(state.kingdoms().get(state.kingdomOf(s)).ruler());
    }

    /**
     * @param s a place
     * @return everybody who would man its walls
     */
    public Roster defenders(Settlement s) {
        Culture culture = content.culture(s.culture());
        Map<TroopKind, Double> trained = new EnumMap<>(TroopKind.class);
        // Horses are no use on a wall, and everybody who can shoot is.
        culture.muster().forEach((k, w) -> trained.put(k, k == TroopKind.LEVY || k.rides() ? 0 : k.shoots() ? w * 1.4 : w));
        Roster r = Roster.share(trained, s.garrison());
        return r.plus(new Roster(Map.of(TroopKind.LEVY, Math.clamp(s.militia() / 3, 4, 30))));
    }

    private Resolver.Side inside(WorldState state, Settlement s) {
        return new Resolver.Side(defenders(s), s.culture(), state.lords().get(castellan(state, s)).skills().martial());
    }

    /**
     * @param type a kind of place
     * @param breached whether there is a hole in its walls
     * @return what a soldier on those walls is worth, compared with one in the field
     */
    public static double walls(SettlementType type, boolean breached) {
        double w = type == SettlementType.TOWN ? TOWN : CASTLE;
        return breached ? 1 + (w - 1) * BREACHED : w;
    }

    // ---- laying, keeping and lifting

    /** Whether there is any point in it: sooner or later the walls come down or the bread runs out, but not for a handful. */
    boolean dares(WorldState state, Host h, Settlement s) {
        return h.troops().size() >= 0.75 * defenders(s).size();
    }

    void lay(WorldState state, Host h, Settlement s, long tick) {
        double stores = (s.type() == SettlementType.TOWN ? 7 : 9) * (1 - 0.6 * s.hunger()) + streams.stream("war/stores", h.id()).nextInt(4);
        Scars old = state.scars().get(s.id());
        state.put(h.moved(s.id(), List.of(), 0).with(Host.Stage.BESIEGING, tick));
        state.put(new Siege(s.id(), h.id(), tick, 0, old != null && old.breach() ? 0.35 : 1, stores, 0));
        Warfare.record(state, ChronicleKind.SIEGE_LAID, Warfare.name(state, h.crown()), s.name(), Warfare.name(state, state.kingdomOf(s)));
    }

    /** A host that turns away leaves whatever it was besieging in peace. */
    void abandon(WorldState state, Host h) {
        for (Siege g : List.copyOf(state.sieges().values())) {
            if (g.host() == h.id()) {
                lift(state, g);
                Warfare.record(state, ChronicleKind.SIEGE_LIFTED, state.settlements().get(g.at()).name(), Warfare.name(state, h.crown()));
            }
        }
    }

    private static void lift(WorldState state, Siege g) {
        state.lift(g.at());
        if (g.breached()) {
            scar(state, g.at(), false, true);
        }
    }

    private static void scar(WorldState state, SettlementId at, boolean gate, boolean breach) {
        Scars old = state.scars().get(at);
        if (gate || breach) {
            state.put(old == null ? new Scars(at, gate, breach, 1) : old.and(gate, breach));
        }
    }

    /** Midnight: masons work, and those inside grow fewer when there is nothing left to eat. */
    void day(WorldState state, long tick) {
        for (Scars s : List.copyOf(state.scars().values())) {
            if (state.sieges().containsKey(s.at())) {
                continue;
            }
            Settlement at = state.settlements().get(s.at());
            Clan owner = state.clans().get(at.owner());
            boolean pays = owner.treasury() >= MASONS * 4;
            if (pays) {
                state.put(owner.withTreasury(owner.treasury() - MASONS));
                state.put(at.withTrade(at.purse() + MASONS, at.market()));
            }
            state.put(s.mended(pays ? MENDED : MENDED / 3));
        }
        for (Siege g : state.sieges().values()) {
            Settlement s = state.settlements().get(g.at());
            if (g.food() < 0 && s.garrison() > 0) {
                state.put(s.withEconomy(s.population(), s.garrison() - Math.max(1, s.garrison() / 10), s.prosperity(), s.loyalty(), s.security(), s.hunger(), s.purse(), s.market()));
            }
        }
    }

    void hour(WorldState state, long tick) {
        for (Siege g : List.copyOf(state.sieges().values())) {
            Settlement s = state.settlements().get(g.at());
            Host h = state.hosts().get(g.host());
            if (h == null || s.ruined() || !state.kingdomOf(s).equals(h.against())) {
                // It has gone over to somebody else, and with it the reason to be here.
                state.lift(g.at());
                for (Battle b : List.copyOf(state.battles().values())) {
                    if (b.assault() && b.near().equals(g.at())) {
                        state.endBattle(b.id());
                        state.disbandHost(b.defender());
                    }
                }
                // Whoever faces an army that came to the rescue fights it first; what becomes of them is settled there.
                if (h != null && state.battles().values().stream().noneMatch(b -> b.attacker() == h.id() || b.defender() == h.id())) {
                    state.put(warfare.homeward(state, h, g.at(), tick));
                }
                continue;
            }
            if (h.stage() != Host.Stage.BESIEGING) {
                continue;
            }
            double pace = Math.clamp(h.troops().size() / 90.0, 0.6, 1.5);
            Siege next = g.with(Math.min(1, g.works() + WORKS * pace), g.bombards() ? Math.max(0, g.wall() - BATTER * pace) : g.wall(), g.food() - 1.0 / CampaignDate.HOURS_PER_DAY);
            state.put(next);
            int hour = (int) (tick % CampaignDate.HOURS_PER_DAY);
            if (next.food() <= -STARVING) {
                state.put(state.wars().get(KingdomPair.of(h.crown(), h.against())).scored(h.crown(), state.day() + 8));
                capture(state, h, s, false, tick);
            } else if (h.troops().size() < 0.5 * defenders(s).size() || next.storms() >= 3) {
                abandon(state, h);
                state.put(warfare.homeward(state, h, g.at(), tick));
            } else if (next.ready() && hour >= EARLIEST - 2 && hour <= LATEST - 2 && resolver.odds(Warfare.side(state, h), inside(state, s), walls(s.type(), next.breached())) >= GOOD) {
                storm(state, next, h, s, tick + 2);
            }
        }
    }

    /** Two hours in which the ladders are carried forward and everybody inside runs to the walls. */
    private void storm(WorldState state, Siege g, Host h, Settlement s, long at) {
        LordId by = castellan(state, s);
        int id = state.nextHost();
        state.put(new Host(id, state.kingdomOf(s), h.crown(), by, Host.Stage.FACING, List.of(new Contingent(by, defenders(s), true)), s.id(), List.of(), 0, at, true));
        state.put(h.with(Host.Stage.FACING, at));
        SettlementSite site = map.site(s.id());
        double[] f = front(map, s.id());
        state.put(new Battle(state.nextBattle(), h.id(), id, site.x(), site.z(), f[0], f[1], g.at(), at, true));
    }

    /** Keeps somebody in command of a garrison, whoever has died overnight. */
    void command(WorldState state, Host h) {
        Settlement s = state.settlements().get(h.at());
        Lord l = state.lords().get(h.marshal());
        if (!l.alive() || !state.clans().get(l.clan()).kingdom().equals(h.crown())) {
            LordId by = castellan(state, s);
            state.put(h.with(List.of(new Contingent(by, h.troops(), true))).led(by));
        }
    }

    /**
     * Lets an assault be decided nobody plays in.
     *
     * @param state world
     * @param b assault
     * @return how it ends
     */
    Toll reckon(WorldState state, Battle b) {
        Settlement s = state.settlements().get(b.near());
        Resolver.Result r = resolver.fight(Warfare.side(state, state.hosts().get(b.attacker())), Warfare.side(state, state.hosts().get(b.defender())),
                walls(s.type(), state.sieges().get(b.near()).breached()), streams.stream("war/battle", b.id()));
        return new Toll(r.firstWon(), r.firstDead(), r.secondDead());
    }

    void conclude(WorldState state, Battle b, Toll toll, long tick) {
        Host a = state.hosts().get(b.attacker());
        Host d = state.hosts().get(b.defender());
        Settlement s = state.settlements().get(b.near());
        Siege g = state.sieges().get(b.near());
        Host left = Warfare.bleed(state, a, toll.attackerDead());
        int deadA = a.troops().size() - left.troops().size();
        int deadD = d.troops().minus(d.troops().minus(toll.defenderDead())).size();
        int levies = Math.min(deadD, toll.defenderDead().of(TroopKind.LEVY));
        state.endBattle(b.id());
        state.disbandHost(d.id());
        state.put(s.withFewer(levies).withEconomy(Math.max(Math.min(s.population(), 20), s.population() - levies), Math.max(0, s.garrison() - (deadD - levies)), s.prosperity(), s.loyalty(),
                s.security(), s.hunger(), s.purse(), s.market()));
        boolean won = toll.attackerWon();
        Host winner = won ? left : d;
        Host loser = won ? d : left;
        state.remember(new Aftermath(b.id(), state.day(), b.near(), winner.crown(), loser.crown(), winner.marshal(), loser.marshal(), won ? a.troops().size() : d.troops().size(),
                won ? d.troops().size() : a.troops().size(), won ? deadA : deadD, won ? deadD : deadA, true));
        Warfare.weary(state, winner.crown(), 0.08);
        Warfare.weary(state, loser.crown(), 0.16);
        Warfare.fame(state, winner.marshal(), 30);
        Warfare.fame(state, loser.marshal(), -10);
        state.changeRelation(KingdomPair.of(a.crown(), d.crown()), -4);
        War w = state.wars().get(KingdomPair.of(a.crown(), d.crown()));
        state.put(w.stormed(winner.crown(), state.day() + 6));
        if (won) {
            left.contingents().forEach(c -> Warfare.fame(state, c.lord(), 10));
            scar(state, s.id(), true, g.breached());
            capture(state, left, state.settlements().get(s.id()), true, tick);
        } else {
            Warfare.record(state, ChronicleKind.ASSAULT_REPELLED, s.name(), Warfare.name(state, a.crown()), Integer.toString(deadA + deadD));
            state.put(g.repelled());
            state.put(left.with(Host.Stage.BESIEGING, tick));
        }
    }

    // ---- changing hands

    /** A place opens its gates, or has them opened; the host leaves some people there and goes home. */
    void capture(WorldState state, Host h, Settlement s, boolean stormed, long tick) {
        KingdomId loser = state.kingdomOf(s);
        KingdomId winner = h.crown();
        Siege g = state.sieges().get(s.id());
        if (g != null) {
            lift(state, g);
        }
        List<Settlement> land = state.holdings(loser);
        long strongholds = land.stream().filter(o -> o.type() != SettlementType.VILLAGE).count();
        boolean last = land.size() == 1 || s.type() != SettlementType.VILLAGE && strongholds == 1;
        War w = state.wars().get(KingdomPair.of(winner, loser));
        if (last && state.standingKingdoms().size() <= Math.max(3, map.settings().kingdomCount() - 1)) {
            // Nobody wants the continent to be one realm short of a balance: the crown keeps its last seat, and pays for it.
            Warfare.tribute(state, loser, winner);
            state.put(warfare.homeward(state, h, s.id(), tick));
            warfare.settle(state, w.pair(), tick);
            return;
        }
        Houses houses = new Houses(content, state);
        houses.transfer(s.id(), heir(state, h, houses));
        Settlement now = state.settlements().get(s.id());
        int people = now.population() + Math.max(0, now.garrison() - LEFT_BEHIND);
        state.put(now.withEconomy(people, s.type() == SettlementType.VILLAGE ? Math.min(now.garrison(), 4) : LEFT_BEHIND, Math.max(0, now.prosperity() - (stormed ? 14 : 5)), now.loyalty(),
                Math.max(0, now.security() - (stormed ? 25 : 10)), now.hunger(), now.purse(), now.market()));
        Warfare.record(state, ChronicleKind.HOLDING_TAKEN, s.name(), Warfare.name(state, loser), Warfare.name(state, winner));
        Warfare.weary(state, loser, s.type() == SettlementType.VILLAGE ? 0.12 : 0.3);
        Warfare.weary(state, winner, s.type() == SettlementType.VILLAGE ? 0.06 : 0.22);
        state.put(state.wars().get(w.pair()).took(winner));
        state.put(warfare.homeward(state, h, s.id(), tick));
        if (last) {
            houses.annex(loser, winner);
            warfare.bury(state, loser, tick);
        }
    }

    /** Whoever led the host is given what it took, unless they have plenty; then it goes to somebody who has little. */
    private static ClanId heir(WorldState state, Host h, Houses houses) {
        ClanId led = state.lords().get(h.marshal()).clan();
        Clan c = state.clans().get(led);
        Kingdom k = state.kingdoms().get(h.crown());
        return !state.isPlayed(k.id()) && !c.player() && !c.extinct() && c.kingdom().equals(k.id()) && Houses.weight(state.holdings(led)) < 8 ? led : houses.leastLanded(k.id());
    }

    /**
     * @param s world
     * @param at a place
     * @return crown that besieges it, or null
     */
    public static KingdomId besieger(StateView s, SettlementId at) {
        Siege g = s.sieges().get(at);
        return g == null ? null : s.hosts().get(g.host()).crown();
    }
}
