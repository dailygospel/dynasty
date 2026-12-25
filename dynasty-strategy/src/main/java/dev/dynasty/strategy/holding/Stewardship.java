package dev.dynasty.strategy.holding;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Good;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.economy.Counter;
import dev.dynasty.strategy.economy.EconomySystem;
import dev.dynasty.strategy.economy.GoodVector;
import dev.dynasty.strategy.economy.Market;
import dev.dynasty.strategy.economy.Prices;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.magic.Arcana;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.Skills;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.sim.HoldingCommand;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.TreeMap;

/**
 * Runs the holdings of whoever plays: what stands there takes effect, builders finish their work, and things happen that
 * need a decision. Settlements without an {@link Estate} are not touched at all.
 */
public final class Stewardship {
    /** Building sites a holding can have at a time. */
    public static final int SITES = 2;
    /** Crews that can be hired; the middle one works at the usual pace for the usual pay. */
    public static final List<Integer> CREWS = List.of(2, 4, 6);
    /** Loyalty below which people refuse to work for their lord as they should. */
    public static final double UNREST = 30;

    private static final int USUAL_CREW = 4;
    /** What a bigger crew costs more, and a smaller one less, for each pair of hands. */
    private static final double HASTE = 0.15;
    /** Days without anything new after a matter was settled. */
    private static final int REST = 2;
    private static final double CHANCE = 0.4;
    /** What a point of skill adds to the odds that a decision turns out well. */
    private static final double LUCK = 0.12;
    private static final int ORDINARY = 9;
    /** What an estate still gives if nobody pays for its upkeep, and if its people are in unrest. */
    private static final double NEGLECT = 0.5;
    private static final Boons REFUSAL = new Boons(Map.of(Boon.HARVEST, -0.15, Boon.CRAFT, -0.15, Boon.DUES, -0.3));

    private final GameContent content;
    private final ContinentMap map;
    private final RandomStreams streams;
    private final HoldingRules rules;

    /**
     * @param content content
     * @param map continent
     * @param streams campaign randomness
     * @param rules what can be built, ordered and decided
     */
    public Stewardship(GameContent content, ContinentMap map, RandomStreams streams, HoldingRules rules) {
        this.content = content;
        this.map = map;
        this.streams = streams;
        this.rules = rules;
    }

    /** @return what can be built, ordered and decided */
    public HoldingRules rules() {
        return rules;
    }

    // ---- what an estate does

    /**
     * @param state world
     * @param at holding
     * @return everything that changes how it fares; nothing where nobody who plays has done anything
     */
    public Boons boons(StateView state, SettlementId at) {
        Boons sum = estate(state, at);
        if (!state.laws().isEmpty()) {
            for (String law : state.laws(state.kingdomOf(state.settlements().get(at))).values()) {
                sum = sum.plus(rules.laws().get(law).boons(), 1);
            }
        }
        return state.rituals().isEmpty() ? sum : sum.plus(Arcana.boons(state, rules.rites(), map, at), 1);
    }

    private Boons estate(StateView state, SettlementId at) {
        Estate e = state.estates().get(at);
        if (e == null) {
            return Boons.NONE;
        }
        Settlement s = state.settlements().get(at);
        Clan owner = state.clans().get(s.owner());
        Boons sum = Boons.NONE;
        for (Map.Entry<String, BuildingType> t : rules.buildings().entrySet()) {
            int standing = (int) e.buildings().stream().filter(b -> b.stands() && b.function().equals(t.getKey())).count();
            sum = sum.plus(t.getValue().boons(), Math.min(standing, t.getValue().most(s.type())));
        }
        for (Policy p : e.policies()) {
            sum = sum.plus(rules.policies().get(p).boons(), 1);
        }
        if (owner.player() && owner.treasury() < upkeep(state, at)) {
            sum = Boons.NONE.plus(sum, NEGLECT);
        }
        if (e.governor().isPresent()) {
            sum = sum.plus(e.governor().get().boons(), 1);
        }
        return owner.player() && s.loyalty() < UNREST ? sum.plus(REFUSAL, 1) : sum;
    }

    /**
     * @param state world
     * @param at holding
     * @return pence a day that its buildings and policies cost whoever holds it
     */
    public long upkeep(StateView state, SettlementId at) {
        Estate e = state.estates().get(at);
        if (e == null) {
            return 0;
        }
        long people = state.settlements().get(at).population();
        return e.buildings().stream().filter(Building::stands).mapToLong(b -> rules.building(b.function()).map(BuildingType::upkeep).orElse(0L)).sum()
                + e.policies().stream().mapToLong(p -> rules.policies().get(p).price() * people / 100).sum();
    }

    /**
     * @param state world
     * @param s settlement
     * @param boons what changes it
     * @return soldiers whoever holds it wants to keep there
     */
    public static int garrison(StateView state, Settlement s, Boons boons) {
        int usual = EconomySystem.garrisonTarget(s.type());
        Estate e = state.estates().get(s.id());
        return e == null ? usual : (int) Math.round(usual * e.garrison().share() + boons.get(Boon.GARRISON));
    }

    // ---- as time goes by

    /**
     * Runs one hour: work that is done is done, whether anybody looks or not.
     *
     * @param state world
     * @param tick strategic tick
     */
    public void hour(WorldState state, long tick) {
        for (Estate e : List.copyOf(state.estates().values())) {
            Estate now = e;
            for (Building b : e.buildings()) {
                if (b.state() == Building.State.RAISING && b.progress(tick) >= 1) {
                    now = now.with(b.with(Building.State.STANDING)).tell(state.day(), Tidings.Kind.BUILT, b.function());
                }
            }
            if (now != e) {
                state.put(now);
            }
        }
    }

    /**
     * Runs one day: whoever plays finds an estate wherever they hold land, and things come up there.
     *
     * @param state world
     */
    public void day(WorldState state) {
        for (Settlement s : List.copyOf(state.settlements().values())) {
            boolean played = !s.ruined() && state.clans().get(s.owner()).player();
            Estate e = state.estates().get(s.id());
            if (e == null) {
                if (played) {
                    state.put(Estate.fresh(s.id(), content.goods().size(), state.day()));
                }
            } else if (s.ruined()) {
                state.abandon(s.id());
            } else if (!played) {
                if (e.isRun()) {
                    state.put(e.abandoned());
                }
            } else {
                run(state, s, e);
            }
        }
    }

    private void run(WorldState state, Settlement s, Estate before) {
        Estate e = before;
        if (e.governor().filter(g -> g.who().startsWith("lord:") && !serves(state, s, g)).isPresent()) {
            e = e.withGovernor(Optional.empty());
        }
        if (s.loyalty() < UNREST && e.tidings().stream().noneMatch(t -> t.kind() == Tidings.Kind.UNREST && t.day() > state.day() - 7)) {
            e = e.tell(state.day(), Tidings.Kind.UNREST);
        }
        if (state.clans().get(s.owner()).treasury() < upkeep(state, s.id()) && e.tidings().stream().noneMatch(t -> t.kind() == Tidings.Kind.UNPAID && t.day() > state.day() - 5)) {
            e = e.tell(state.day(), Tidings.Kind.UNPAID);
        }
        state.put(e);
        if (e.matter().isPresent()) {
            if (state.day() - e.matter().get().day() >= Matter.PATIENCE) {
                settle(state, s.id(), undecided(state, e), e.governor().map(Governor::name).orElse("-"));
            }
        } else if (state.day() > e.quiet()) {
            SplittableRandom rng = streams.stream("holding/matter/" + s.id().value(), state.day());
            if (rng.nextDouble() < CHANCE) {
                Estate asked = e;
                pick(state, s, rng).ifPresent(k -> state.put(asked.asked(new Matter(k.id(), state.day())).tell(state.day(), Tidings.Kind.ASKED, k.id())));
            }
        }
    }

    /** Whether a noble who governs is still alive and of the same realm. */
    private static boolean serves(StateView state, Settlement s, Governor g) {
        var lord = state.lords().get(new dev.dynasty.strategy.id.LordId(Integer.parseInt(g.who().substring(5))));
        return lord != null && lord.alive() && state.clans().get(lord.clan()).kingdom().equals(state.kingdomOf(s));
    }

    private Optional<MatterKind> pick(StateView state, Settlement s, SplittableRandom rng) {
        String last = state.estates().get(s.id()).tidings().stream().filter(t -> t.kind() == Tidings.Kind.ASKED).reduce((a, b) -> b).map(t -> t.args().get(0)).orElse("");
        List<MatterKind> can = rules.matters().values().stream()
                .filter(k -> !k.id().equals(last) && k.when().stream().allMatch(d -> d.met(x -> value(state, s, x)))).toList();
        double at = rng.nextDouble() * can.stream().mapToDouble(MatterKind::weight).sum();
        for (MatterKind k : can) {
            at -= k.weight();
            if (at < 0) {
                return Optional.of(k);
            }
        }
        return Optional.empty();
    }

    /**
     * @param state world
     * @param s holding
     * @param subject what is looked at, as in a {@link Demand}
     * @return its value; whether something is there is 1 or 0
     */
    double value(StateView state, Settlement s, String subject) {
        Estate e = state.estates().get(s.id());
        SettlementSite site = map.site(s.id());
        int colon = subject.indexOf(':');
        if (colon > 0) {
            String what = subject.substring(colon + 1);
            return switch (subject.substring(0, colon)) {
                case "building" -> e != null && e.has(what) ? 1 : 0;
                case "policy" -> e != null && e.policies().stream().anyMatch(p -> p.key().equals(what)) ? 1 : 0;
                case "yield" -> site.yields().getOrDefault(DynastyId.parse("dynasty:" + what), 0.0) > 0 ? 1 : 0;
                default -> throw new IllegalArgumentException("Unknown subject " + subject);
            };
        }
        return switch (subject) {
            case "prosperity" -> s.prosperity();
            case "loyalty" -> s.loyalty();
            case "security" -> s.security();
            case "people" -> s.population();
            case "soldiers" -> s.garrison();
            case "crowd" -> (double) s.population() / site.capacity();
            case "season" -> Math.floorMod(state.day(), (long) CampaignDate.DAYS_PER_YEAR) / CampaignDate.DAYS_PER_SEASON;
            default -> throw new IllegalArgumentException("Unknown subject " + subject);
        };
    }

    // ---- decisions

    /** A governor does what they are best at, if it can be paid. Without one nobody does anything. */
    private int undecided(StateView state, Estate e) {
        List<MatterKind.Choice> choices = rules.matters().get(e.matter().orElseThrow().kind()).choices();
        if (e.governor().isEmpty()) {
            return choices.size() - 1;
        }
        Skills skills = e.governor().get().skills();
        int best = choices.size() - 1;
        for (int i = choices.size() - 2; i >= 0; i--) {
            boolean better = best == choices.size() - 1 || skill(skills, choices.get(i).skill()) >= skill(skills, choices.get(best).skill());
            if (better && refusal(state, e, choices.get(i)).isEmpty()) {
                best = i;
            }
        }
        return best;
    }

    private static int skill(Skills s, String name) {
        return switch (name) {
            case "martial" -> s.martial();
            case "stewardship" -> s.stewardship();
            case "diplomacy" -> s.diplomacy();
            case "learning" -> s.learning();
            default -> throw new IllegalArgumentException("Unknown skill " + name);
        };
    }

    /**
     * @param state world
     * @param e estate
     * @param c a choice
     * @return why its lord cannot choose it: {@code coin} or {@code goods}; empty if they can
     */
    public String refusal(StateView state, Estate e, MatterKind.Choice c) {
        Clan owner = state.clans().get(state.settlements().get(e.settlement()).owner());
        if (owner.treasury() < c.coin()) {
            return "coin";
        }
        return c.goods().entrySet().stream().allMatch(g -> e.stores().get(good(g.getKey())) >= g.getValue()) ? "" : "goods";
    }

    /**
     * Chances that a choice turns out in one way or another.
     *
     * @param state world
     * @param e estate
     * @param c choice
     * @return share by outcome, in order
     */
    public List<Double> odds(StateView state, Estate e, MatterKind.Choice c) {
        Skills skills = e.governor().map(Governor::skills)
                .orElseGet(() -> state.lords().get(state.clans().get(state.settlements().get(e.settlement()).owner()).head()).skills());
        double favour = Math.max(0.3, 1 + LUCK * (skill(skills, c.skill()) - ORDINARY));
        double[] w = c.outcomes().stream().mapToDouble(o -> o.weight() * (o.good() ? favour : 1)).toArray();
        double sum = java.util.Arrays.stream(w).sum();
        return java.util.Arrays.stream(w).mapToObj(x -> x / sum).toList();
    }

    /**
     * Decides what waits for an answer.
     *
     * @param state world
     * @param at holding
     * @param choice position of the choice
     * @param by who decided, if it was not its lord
     * @return why not; empty if it was done
     */
    public String settle(WorldState state, SettlementId at, int choice, String by) {
        Estate e = state.estates().get(at);
        if (e == null || e.matter().isEmpty()) {
            return "matter";
        }
        Matter m = e.matter().get();
        List<MatterKind.Choice> choices = rules.matters().get(m.kind()).choices();
        if (choice < 0 || choice >= choices.size()) {
            return "matter";
        }
        MatterKind.Choice c = choices.get(choice);
        String no = refusal(state, e, c);
        if (!no.isEmpty()) {
            return no;
        }
        List<Double> odds = odds(state, e, c);
        // The day it came up decides, so that waiting or loading an older save does not roll again.
        double roll = streams.stream("holding/outcome/" + at.value() + "/" + m.kind() + "/" + c.id(), m.day()).nextDouble();
        int i = 0;
        while (i < odds.size() - 1 && roll >= odds.get(i)) {
            roll -= odds.get(i++);
        }
        MatterKind.Outcome o = c.outcomes().get(i);
        for (Map.Entry<String, Integer> g : c.goods().entrySet()) {
            e = e.withStores(good(g.getKey()), -g.getValue());
        }
        for (Map.Entry<String, Integer> g : o.goods().entrySet()) {
            e = e.withStores(good(g.getKey()), g.getValue());
        }
        pay(state, at, c.coin() - o.coin());
        state.put(change(state.settlements().get(at), o));
        state.put(e.settled(state.day() + REST).tell(state.day(), Tidings.Kind.SETTLED, m.kind(), c.id(), o.id(), by));
        return "";
    }

    /** Moves coin from a lord's chest to the people of a holding, or back, as far as there is any. */
    private static void pay(WorldState state, SettlementId at, long pence) {
        Settlement s = state.settlements().get(at);
        Clan owner = state.clans().get(s.owner());
        long moved = pence >= 0 ? Math.min(pence, owner.treasury()) : -Math.min(-pence, s.purse());
        state.put(owner.withTreasury(owner.treasury() - moved));
        state.put(s.withTrade(s.purse() + moved, s.market()));
    }

    private Settlement change(Settlement s, MatterKind.Outcome o) {
        long[] stock = s.market().stock().toArray();
        for (Good g : content.goods()) {
            if (g.isFood()) {
                stock[g.index()] = (long) (stock[g.index()] * (1 + o.food()));
            }
        }
        int people = Math.max(Math.min(s.population(), 20), (int) Math.round(s.population() * (1 + o.people())));
        return s.withEconomy(people, Math.max(0, s.garrison() + o.soldiers()), Math.clamp(s.prosperity() + o.prosperity(), 0.0, 100.0),
                Math.clamp(s.loyalty() + o.loyalty(), 0.0, 100.0), Math.clamp(s.security() + o.security(), 0.0, 100.0), s.hunger(), s.purse(),
                new Market(GoodVector.of(stock), s.market().demand(), s.market().price()));
    }

    // ---- building

    private Good good(String name) {
        return content.good(DynastyId.parse("dynasty:" + name)).orElseThrow();
    }

    /**
     * @param state world
     * @param at holding
     * @param type kind of building
     * @param plan blueprint
     * @param crew builders
     * @return what it would take
     */
    public Quote quote(StateView state, SettlementId at, BuildingType type, String plan, int crew) {
        Settlement s = state.settlements().get(at);
        Estate e = state.estates().get(at);
        double size = type.plans(s.type()).getOrDefault(plan, 1.0);
        Map<String, Integer> goods = new TreeMap<>();
        Map<String, Integer> have = new TreeMap<>();
        Map<String, Integer> buy = new TreeMap<>();
        Map<String, Integer> lacking = new TreeMap<>();
        long pence = 0;
        for (Map.Entry<String, Integer> g : type.goods().entrySet()) {
            int need = (int) Math.ceil(g.getValue() * size);
            Good good = good(g.getKey());
            int stored = e == null ? 0 : (int) Math.min(need, e.stores().get(good));
            goods.put(g.getKey(), need);
            if (stored > 0) {
                have.put(g.getKey(), stored);
            }
            int left = need - stored;
            int bought = 0;
            for (Settlement m : merchants(state, s)) {
                Counter.Deal d = Counter.buy(m, good, left - bought);
                bought += d.units();
                pence += d.pence();
            }
            if (bought > 0) {
                buy.put(g.getKey(), bought);
            }
            if (bought < left) {
                lacking.put(g.getKey(), left - bought);
            }
        }
        double pay = 1 + HASTE * (crew - USUAL_CREW) / 2;
        return new Quote(goods, have, buy, pence, Math.round(type.wages() * size * pay), (int) Math.ceil(type.hours() * size * USUAL_CREW / crew), lacking);
    }

    /** Who sells building materials to a holding: its own people first, then its market town. */
    private List<Settlement> merchants(StateView state, Settlement s) {
        List<Settlement> l = new ArrayList<>(List.of(s));
        Settlement town = state.settlements().get(map.site(s.id()).marketTown());
        if (!town.id().equals(s.id()) && !town.ruined()) {
            l.add(town);
        }
        return l;
    }

    /**
     * Sets builders to work.
     *
     * @param state world
     * @param c what to build
     * @param tick strategic tick
     * @return why not; empty if they have begun
     */
    public String raise(WorldState state, HoldingCommand.Raise c, long tick) {
        Settlement s = state.settlements().get(c.settlement());
        BuildingType type = rules.buildings().get(c.function());
        String no = room(state, s, type, c.box());
        if (!no.isEmpty()) {
            return no;
        }
        if (!type.plans(s.type()).containsKey(c.plan()) || !CREWS.contains(c.crew())) {
            return "plan";
        }
        if (estate(state, s.id()).sites() >= SITES) {
            return "sites";
        }
        Quote q = quote(state, s.id(), type, c.plan(), c.crew());
        if (!q.lacking().isEmpty()) {
            return "goods";
        }
        if (state.clans().get(s.owner()).treasury() < q.total()) {
            return "coin";
        }
        Estate e = estate(state, s.id());
        for (Map.Entry<String, Integer> g : q.fromStores().entrySet()) {
            e = e.withStores(good(g.getKey()), -g.getValue());
        }
        q.toBuy().forEach((g, n) -> purchase(state, s.id(), good(g), n));
        pay(state, s.id(), q.wages());
        state.put(e.add(new Building(e.next(), type.id(), c.plan(), c.turns() & 3, c.box(), Building.State.RAISING, tick, q.hours(), c.crew(), 0)));
        return "";
    }

    private void purchase(WorldState state, SettlementId at, Good good, int units) {
        int left = units;
        for (Settlement was : merchants(state, state.settlements().get(at))) {
            Settlement m = state.settlements().get(was.id());
            Counter.Deal d = Counter.buy(m, good, left);
            if (d.units() > 0) {
                long[] stock = m.market().stock().toArray();
                long[] price = m.market().price().toArray();
                stock[good.index()] -= d.units() * Market.UNIT;
                price[good.index()] = Prices.of(good, m.population(), m.market().demand().get(good), stock[good.index()]);
                state.put(m.withTrade(m.purse() + d.pence(), new Market(GoodVector.of(stock), m.market().demand(), GoodVector.of(price))));
                Clan owner = state.clans().get(state.settlements().get(at).owner());
                state.put(owner.withTreasury(owner.treasury() - d.pence()));
                left -= d.units();
            }
        }
    }

    /** Whether a building can go somewhere: why not, or nothing if it can. */
    private String room(StateView state, Settlement s, BuildingType type, Box box) {
        if (type == null || type.most(s.type()) == 0) {
            return "kind";
        }
        Estate e = state.estates().get(s.id());
        if (e != null && e.count(type.id()) >= type.most(s.type())) {
            return "most";
        }
        return e != null && e.buildings().stream().anyMatch(b -> b.box().meets(box)) ? "overlap" : "";
    }

    /**
     * Enters a building somebody put up themselves. That it is one has been checked in the world.
     *
     * @param state world
     * @param c what was built
     * @param tick strategic tick
     * @return why not; empty if it was entered
     */
    public String register(WorldState state, HoldingCommand.Register c, long tick) {
        Settlement s = state.settlements().get(c.settlement());
        String no = room(state, s, rules.buildings().get(c.function()), c.box());
        if (no.isEmpty()) {
            Estate e = estate(state, s.id());
            state.put(e.add(new Building(e.next(), c.function(), "", 0, c.box(), Building.State.STANDING, tick, 0, 0, 0)).tell(state.day(), Tidings.Kind.BUILT, c.function()));
        }
        return no;
    }

    /**
     * Notes whether a finished building still is what it was.
     *
     * @param state world
     * @param c what was found
     * @return why not; empty if it was noted
     */
    public String inspect(WorldState state, HoldingCommand.Inspect c) {
        Estate e = estate(state, c.settlement());
        Building b = e.building(c.building()).orElse(null);
        if (b == null || b.state() == Building.State.RAISING) {
            return "building";
        }
        if (b.stands() != c.sound()) {
            state.put(e.with(b.with(c.sound() ? Building.State.STANDING : Building.State.BROKEN))
                    .tell(state.day(), c.sound() ? Tidings.Kind.MENDED : Tidings.Kind.BROKEN, b.function()));
        }
        return "";
    }

    private Estate estate(WorldState state, SettlementId at) {
        Estate e = state.estates().get(at);
        return e != null ? e : Estate.fresh(at, content.goods().size(), state.day());
    }

    /**
     * Does what the lord of a holding asks for.
     *
     * @param state world
     * @param command what
     * @param tick strategic tick
     * @return why not, in one word; empty if it was done
     */
    public String apply(WorldState state, HoldingCommand command, long tick) {
        Settlement s = state.settlements().get(command.settlement());
        if (s == null || s.ruined() || !state.clans().get(s.owner()).player()) {
            return "owner";
        }
        return switch (command) {
            case HoldingCommand.Raise c -> raise(state, c, tick);
            case HoldingCommand.Register c -> register(state, c, tick);
            case HoldingCommand.Inspect c -> inspect(state, c);
            case HoldingCommand.Lay c -> {
                Estate e = estate(state, s.id());
                e.building(c.building()).ifPresent(b -> state.put(e.with(b.withLaid(c.laid()))));
                yield "";
            }
            case HoldingCommand.Strike c -> {
                Estate e = estate(state, s.id());
                if (e.building(c.building()).isEmpty()) {
                    yield "building";
                }
                state.put(e.without(c.building()));
                yield "";
            }
            case HoldingCommand.Store c -> {
                Good g = content.good(c.good()).orElse(null);
                if (g == null || c.units() <= 0) {
                    yield "goods";
                }
                state.put(estate(state, s.id()).withStores(g, c.units()));
                yield "";
            }
            case HoldingCommand.Order c -> {
                state.put(estate(state, s.id()).with(c.policy(), c.on()));
                yield "";
            }
            case HoldingCommand.Man c -> {
                state.put(estate(state, s.id()).with(c.garrison()));
                yield "";
            }
            case HoldingCommand.Appoint c -> {
                // Nobody can be in two places.
                c.governor().ifPresent(g -> List.copyOf(state.estates().values()).stream()
                        .filter(e -> e.governor().filter(o -> o.who().equals(g.who())).isPresent()).forEach(e -> state.put(e.withGovernor(Optional.empty()))));
                state.put(estate(state, s.id()).withGovernor(c.governor()));
                yield "";
            }
            case HoldingCommand.Decide c -> settle(state, s.id(), c.choice(), "");
        };
    }
}
