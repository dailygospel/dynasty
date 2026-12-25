package dev.dynasty.strategy.sim;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Good;
import dev.dynasty.core.event.EventBus;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.core.time.GameClock;
import dev.dynasty.core.time.MutableGameClock;
import dev.dynasty.strategy.diplomacy.Allegiance;
import dev.dynasty.strategy.diplomacy.Embassies;
import dev.dynasty.strategy.diplomacy.Envoy;
import dev.dynasty.strategy.diplomacy.Evaluation;
import dev.dynasty.strategy.diplomacy.Motive;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.diplomacy.Statecraft;
import dev.dynasty.strategy.economy.Counter;
import dev.dynasty.strategy.economy.EconomySystem;
import dev.dynasty.strategy.economy.GoodVector;
import dev.dynasty.strategy.economy.Market;
import dev.dynasty.strategy.economy.Prices;
import dev.dynasty.strategy.holding.HoldingRules;
import dev.dynasty.strategy.holding.Law;
import dev.dynasty.strategy.holding.Stewardship;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.magic.Arcana;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Houses;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Secession;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.Sovereignty;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.travel.Wayfaring;
import dev.dynasty.strategy.war.Warfare;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Genesis;
import java.util.ArrayList;
import java.util.List;

/**
 * Default {@link StrategicWorld}. Each tick runs in the order documented in SYSTEMS.md §1: clock, holdings, economy, noble
 * lives, outlaws and quarrels (daily, at midnight), parties and hosts on the road, battles, then events. All state is in the clock and {@link WorldState}; daily randomness is derived
 * from the seed and the date. So saving and loading at any tick cannot change what happens next.
 */
public final class Simulation implements StrategicWorld {
    /** Security gained by a settlement when somebody rids it of its outlaws. */
    private static final double RELIEF = 6;
    /** Share of its people a settlement loses to what climbs out of the ground, and how much less safe the rest feel. */
    private static final double SCOURGED = 0.07;
    private static final double FEAR = 25;
    /** Days after which overgrown realms may crack, and how likely they do it then, against a year of history. */
    private static final int SEASON = 28;
    private static final double UNREST = 0.5;
    /** What it counts that somebody of standing has spoken for something. */
    private static final double HEARD = 0.4;

    private final ContinentMap map;
    private final WorldState state;
    private final MutableGameClock clock;
    private final EconomySystem economy;
    private final Houses houses;
    private final Wayfaring wayfaring;
    private final Statecraft statecraft;
    private final Embassies embassies;
    private final Warfare warfare;
    private final Secession secession;
    private final Allegiance allegiance;
    private final Sovereignty sovereignty;
    private final Stewardship stewardship;
    private final Arcana arcana;
    private final GameContent content;
    private final RandomStreams streams;
    private final EventBus events;
    private int published;

    /**
     * Resumes a world.
     *
     * @param content content
     * @param map continent
     * @param state world state; the simulation takes ownership
     * @param tick strategic ticks since campaign start
     * @param events bus on which new chronicle entries are posted
     */
    public Simulation(GameContent content, ContinentMap map, WorldState state, long tick, EventBus events) {
        this.map = map;
        this.state = state;
        this.clock = new MutableGameClock(tick);
        this.streams = new RandomStreams(map.settings().seed());
        this.stewardship = new Stewardship(content, map, streams, HoldingRules.loadBundled(content));
        this.economy = new EconomySystem(content, map, streams, stewardship);
        this.houses = new Houses(content, state);
        this.wayfaring = new Wayfaring(map, streams);
        this.statecraft = new Statecraft(map);
        this.embassies = new Embassies(statecraft, streams);
        this.arcana = new Arcana(map, stewardship);
        this.warfare = new Warfare(content, map, streams, statecraft, stewardship.rules().laws(), arcana);
        this.allegiance = new Allegiance(map, stewardship.rules());
        this.sovereignty = new Sovereignty(content, state, houses);
        this.secession = new Secession(content, state, houses, map.roads(), map.settings().kingdomCount() + 1);
        this.content = content;
        this.events = events;
        // A new campaign, or one saved before lords took to the road.
        wayfaring.muster(state, tick);
        this.published = state.chronicle().size();
    }

    /**
     * Creates a new campaign.
     *
     * @param settings settings
     * @param content content
     * @param events bus on which new chronicle entries are posted
     * @return the world at tick 0
     */
    public static Simulation create(CampaignSettings settings, GameContent content, EventBus events) {
        Genesis g = Genesis.create(settings, content);
        return new Simulation(content, g.map(), g.state(), 0, events);
    }

    @Override
    public ContinentMap map() {
        return map;
    }

    @Override
    public StateView state() {
        return state;
    }

    @Override
    public GameClock clock() {
        return clock;
    }

    /**
     * @param hideout position in {@code ContinentMap.pointsOfInterest()}
     * @return the settlement that suffers most from the outlaws there
     */
    public SettlementId victimOf(int hideout) {
        return wayfaring.victim(hideout);
    }

    /** @return how holdings fare that somebody plays */
    public Stewardship stewardship() {
        return stewardship;
    }

    /** @return how crowns make up their minds */
    public Statecraft statecraft() {
        return statecraft;
    }

    /** @return aether, and the rituals it is burnt for */
    public Arcana arcana() {
        return arcana;
    }

    /** @return how lords think about whom they serve */
    public Allegiance allegiance() {
        return allegiance;
    }

    /**
     * What a crown would make of a proposal if somebody of standing spoke for it.
     *
     * @param crown whose counsel
     * @param other crown it is about
     * @param what proposal
     * @return what it would decide
     */
    public Evaluation counselled(KingdomId crown, KingdomId other, Proposal what) {
        Evaluation e = statecraft.weigh(state, crown, other, what);
        List<Evaluation.Reason> reasons = new ArrayList<>(e.reasons());
        reasons.add(new Evaluation.Reason(Motive.COUNSEL, HEARD));
        return new Evaluation(e.utility() + HEARD, reasons);
    }

    /** @return the content this world is made of */
    public GameContent content() {
        return content;
    }

    /** @return an independent copy of the state, for saving off-thread */
    public WorldState snapshot() {
        return state.copy();
    }

    @Override
    public void advance(long ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks < 0");
        }
        for (long i = 0; i < ticks; i++) {
            long tick = clock.advance();
            if (tick % CampaignDate.HOURS_PER_DAY == 0) {
                state.setDay(tick / CampaignDate.HOURS_PER_DAY);
                stewardship.day(state);
                arcana.day(state);
                economy.day(state);
                houses.birthdays(streams.stream("houses/day", state.day()));
                wayfaring.day(state, tick);
                if (state.day() % SEASON == 0) {
                    secession.attempt(UNREST, streams.stream("realm/unrest", state.day()));
                }
                embassies.day(state);
                warfare.day(state, tick);
            }
            stewardship.hour(state, tick);
            wayfaring.hour(state, tick);
            warfare.hour(state, tick);
            publish();
        }
    }

    private void publish() {
        for (; published < state.chronicle().size(); published++) {
            ChronicleEntry e = state.chronicle().get(published);
            events.enqueue(e);
        }
        events.drain();
    }

    @Override
    public CommandResult apply(StrategicCommand command) {
        CommandResult r = switch (command) {
            case StrategicCommand.SetTaxPolicy c -> {
                Settlement s = state.settlements().get(c.settlement());
                if (s == null || s.ruined()) {
                    yield new CommandResult.Rejected("No such settlement: " + c.settlement());
                }
                state.put(s.withTax(c.policy()));
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.TransferHolding c -> transfer(c);
            case StrategicCommand.Buy c -> buy(c);
            case StrategicCommand.Sell c -> sell(c);
            case StrategicCommand.Spend c -> pay(c.settlement(), c.pence());
            case StrategicCommand.Reward c -> pay(c.settlement(), Math.negateExact(c.pence()));
            case StrategicCommand.PaySword c -> {
                Kingdom k = state.kingdoms().get(c.kingdom());
                if (k == null || k.fallen() || c.pence() <= 0 || k.treasury() < c.pence()) {
                    yield new CommandResult.Rejected("The crown cannot pay");
                }
                state.put(k.withTreasury(k.treasury() - c.pence()));
                balance(-c.pence());
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.SwearFealty c -> {
                Kingdom k = state.kingdoms().get(c.kingdom());
                if (k == null || k.fallen() || c.name().isBlank() || c.house().isBlank()) {
                    yield new CommandResult.Rejected("There is nobody to swear to");
                }
                houses.swear(c.name(), c.female(), c.house(), content.culture(c.culture()), c.kingdom());
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.ChangeFealty c -> {
                Clan clan = state.clans().get(c.clan());
                Kingdom k = state.kingdoms().get(c.kingdom());
                if (clan == null || !clan.player() || k == null || k.fallen() || clan.kingdom().equals(k.id())
                        || state.kingdoms().get(clan.kingdom()).rulingClan().equals(clan.id())) {
                    yield new CommandResult.Rejected("No oath to change");
                }
                houses.defect(clan.id(), k.id());
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.GrantFief c -> {
                Settlement s = state.settlements().get(c.settlement());
                Clan to = state.clans().get(c.clan());
                if (s == null || s.ruined() || to == null || to.extinct() || s.owner().equals(to.id()) || !state.kingdomOf(s).equals(to.kingdom())) {
                    yield new CommandResult.Rejected("That is not the crown's to give");
                }
                houses.enfeoff(s.id(), to.id());
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.DrawIncome c -> {
                Clan clan = state.clans().get(c.clan());
                if (clan == null || !clan.player() || c.pence() <= 0 || clan.treasury() < c.pence()) {
                    yield new CommandResult.Rejected("The chest does not hold that much");
                }
                state.put(clan.withTreasury(clan.treasury() - c.pence()));
                balance(-c.pence());
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.FillChest c -> {
                Clan clan = state.clans().get(c.clan());
                if (clan == null || !clan.player() || c.pence() <= 0) {
                    yield new CommandResult.Rejected("No such chest");
                }
                state.put(clan.withTreasury(clan.treasury() + c.pence()));
                balance(c.pence());
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.Scourge c -> {
                Settlement s = state.settlements().get(c.settlement());
                if (s == null || s.ruined()) {
                    yield new CommandResult.Rejected("Nobody lives there");
                }
                state.put(s.withFewer((int) Math.ceil(s.population() * SCOURGED)).withSafer(-FEAR));
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.ShiftAether c -> {
                double then = state.aether().getOrDefault(c.clan(), 0.0) + c.amount();
                if (!state.clans().containsKey(c.clan()) || !(then >= 0)) {
                    yield new CommandResult.Rejected("There is not enough aether");
                }
                state.keepAether(c.clan(), Math.min(then, arcana.room(state, c.clan())));
                yield new CommandResult.Accepted();
            }
            case CrownCommand c -> crown(c);
            case HoldingCommand c -> {
                String no = stewardship.apply(state, c, clock.tick());
                yield no.isEmpty() ? new CommandResult.Accepted() : new CommandResult.Rejected(no);
            }
            case StrategicCommand.StrikeOutlaws c -> {
                OutlawBand b = state.outlaws().get(c.hideout());
                if (b == null || c.fallen() <= 0 || b.strength() == 0) {
                    yield new CommandResult.Rejected("No outlaws there");
                }
                wayfaring.strike(state, b, c.fallen());
                Settlement near = state.settlements().get(wayfaring.victim(c.hideout()));
                if (state.outlaws().get(c.hideout()).strength() == 0 && !near.ruined()) {
                    state.put(near.withSafer(RELIEF));
                }
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.StrikeParty c -> {
                Party p = state.parties().get(c.leader());
                if (p == null || c.fallen() <= 0) {
                    yield new CommandResult.Rejected("No such party");
                }
                state.put(p.withSoldiers(Math.max(0, p.soldiers() - c.fallen())));
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.Provoke c -> {
                if (!state.kingdoms().containsKey(c.kingdom()) || !warfare.provoke(state, c.kingdom())) {
                    yield new CommandResult.Rejected("Nobody to quarrel with");
                }
                publish();
                yield new CommandResult.Accepted();
            }
            case StrategicCommand.Counsel c -> counsel(c);
            case StrategicCommand.HoldBattle c -> warfare.hold(state, c.battle(), c.until()) ? new CommandResult.Accepted() : new CommandResult.Rejected("No such battle");
            case StrategicCommand.ConcludeBattle c -> {
                if (!warfare.conclude(state, c.battle(), c.toll(), clock.tick())) {
                    yield new CommandResult.Rejected("No such battle");
                }
                publish();
                yield new CommandResult.Accepted();
            }
        };
        return r;
    }

    private CommandResult counsel(StrategicCommand.Counsel c) {
        Kingdom us = state.kingdoms().get(c.kingdom());
        Kingdom them = state.kingdoms().get(c.other());
        if (us == null || us.fallen() || them == null || them.fallen() || us.id().equals(them.id())) {
            return new CommandResult.Rejected("No such crown");
        }
        // Whoever wears the crown needs nobody's leave.
        boolean played = state.isPlayed(us.id());
        if (c.proposal() == Proposal.HOMAGE && (!played || state.isPlayed(them.id()))) {
            return new CommandResult.Rejected("No such proposal");
        }
        Evaluation ours = counselled(us.id(), them.id(), c.proposal());
        if (!played && !ours.accepts()) {
            return new CommandResult.Rejected("ours:" + against(ours));
        }
        if (c.proposal() != Proposal.WAR) {
            Evaluation theirs = statecraft.weigh(state, them.id(), us.id(), c.proposal());
            if (!theirs.accepts()) {
                return new CommandResult.Rejected("theirs:" + against(theirs));
            }
        }
        boolean done = switch (c.proposal()) {
            case WAR -> warfare.declare(state, us.id(), them.id());
            case PEACE -> warfare.settle(state, KingdomPair.of(us.id(), them.id()), clock.tick());
            case HOMAGE -> {
                kneel(them.id(), us.id());
                yield true;
            }
            case ALLIANCE, PACT, TRADE -> {
                embassies.seal(state, us.id(), them.id(), c.proposal());
                yield true;
            }
        };
        publish();
        return done ? new CommandResult.Accepted() : new CommandResult.Rejected("ours:" + Motive.BUSY.key());
    }

    /** One crown takes another as its liege: its houses keep their land, and its wars are over. */
    private void kneel(KingdomId who, KingdomId liege) {
        Kingdom k = state.kingdoms().get(who);
        houses.annex(who, liege);
        warfare.bury(state, who, clock.tick());
        state.record(new ChronicleEntry(state.day(), ChronicleKind.HOMAGE_DONE, List.of(k.name(), state.kingdoms().get(liege).name())));
    }

    private CommandResult crown(CrownCommand command) {
        String no = switch (command) {
            case CrownCommand.Declare c -> {
                String why = Sovereignty.refusal(state, c.clan());
                if (!why.isEmpty()) {
                    yield why;
                }
                KingdomId old = state.clans().get(c.clan()).kingdom();
                Kingdom k = sovereignty.declare(c.clan(), c.followers(), streams.stream("realm/independence", clock.tick()));
                warfare.rebellion(state, old, k.id());
                yield "";
            }
            case CrownCommand.Enact c -> {
                Law law = stewardship.rules().laws().get(c.law().isEmpty() ? state.laws(c.kingdom()).getOrDefault(c.subject(), "") : c.law());
                if (law == null || !law.subject().equals(c.subject()) || !reigns(c.kingdom()) || state.laws(c.kingdom()).getOrDefault(c.subject(), "").equals(c.law())) {
                    yield "No such law";
                }
                sovereignty.enact(c.kingdom(), c.subject(), c.law(), law.title());
                yield "";
            }
            case CrownCommand.Answer c -> answer(c);
            case CrownCommand.Realign c -> {
                if (!Sovereignty.canRealign(state, c.clan(), c.to())) {
                    yield "They cannot leave";
                }
                sovereignty.realign(c.clan(), c.to());
                yield "";
            }
            case CrownCommand.RaiseHouse c -> {
                Settlement s = state.settlements().get(c.at());
                if (s == null || s.ruined() || !state.clans().get(s.owner()).player() || !reigns(state.kingdomOf(s)) || !state.kingdoms().get(state.kingdomOf(s)).rulingClan().equals(s.owner())
                        || state.kingdoms().get(state.kingdomOf(s)).capital().equals(s.id()) || state.sieges().containsKey(s.id())) {
                    yield "That is not yours to give";
                }
                sovereignty.raise(s.id(), streams.stream("realm/raised", clock.tick()));
                yield "";
            }
            case CrownCommand.Invoke c -> {
                String why = arcana.refusal(state, c.kingdom(), c.rite(), c.at());
                if (why.isEmpty()) {
                    arcana.begin(state, c.kingdom(), c.rite(), c.at());
                }
                yield why;
            }
            case CrownCommand.Wed c -> {
                if (!Sovereignty.canWed(state, c.clan(), c.spouse())) {
                    yield "There will be no wedding";
                }
                sovereignty.wed(c.clan(), c.spouse());
                yield "";
            }
        };
        publish();
        return no.isEmpty() ? new CommandResult.Accepted() : new CommandResult.Rejected(no);
    }

    private boolean reigns(KingdomId k) {
        return state.kingdoms().containsKey(k) && !state.kingdoms().get(k).fallen() && state.isPlayed(k);
    }

    private String answer(CrownCommand.Answer c) {
        Envoy e = state.envoys().stream().filter(x -> x.from().equals(c.from()) && x.to().equals(c.to()) && x.what() == c.what()).findFirst().orElse(null);
        if (e == null) {
            return "Nobody waits for that";
        }
        if (c.yes()) {
            if (c.what() == Proposal.PEACE) {
                if (!warfare.settle(state, KingdomPair.of(c.from(), c.to()), clock.tick())) {
                    return "A battle is about to be fought";
                }
            } else {
                embassies.seal(state, c.from(), c.to(), c.what());
            }
        } else {
            state.changeRelation(KingdomPair.of(c.from(), c.to()), -3);
        }
        state.dismiss(e);
        return "";
    }

    private static String against(Evaluation e) {
        return e.reasons().stream().filter(r -> r.weight() < 0).findFirst().map(r -> r.motive().key()).orElse(Motive.BURDEN.key());
    }

    private CommandResult buy(StrategicCommand.Buy c) {
        Settlement s = state.settlements().get(c.settlement());
        Good good = content.good(c.good()).orElse(null);
        if (s == null || s.ruined() || good == null || c.units() <= 0) {
            return new CommandResult.Rejected("No such trade");
        }
        Counter.Deal deal = Counter.buy(s, good, c.units());
        if (deal.units() < c.units()) {
            return new CommandResult.Rejected("Not enough in store");
        }
        if (deal.pence() > c.most()) {
            return new CommandResult.Rejected("The price has risen");
        }
        deal(s, good, -c.units(), deal.pence());
        return new CommandResult.Accepted();
    }

    private CommandResult sell(StrategicCommand.Sell c) {
        Settlement s = state.settlements().get(c.settlement());
        Good good = content.good(c.good()).orElse(null);
        if (s == null || s.ruined() || good == null || c.units() <= 0) {
            return new CommandResult.Rejected("No such trade");
        }
        Counter.Deal deal = Counter.sell(s, good, c.units());
        if (deal.units() < c.units()) {
            return new CommandResult.Rejected("The merchants are short of coin");
        }
        if (deal.pence() < c.least()) {
            return new CommandResult.Rejected("The price has fallen");
        }
        deal(s, good, c.units(), -deal.pence());
        return new CommandResult.Accepted();
    }

    /** Moves goods and coin between a town and somebody outside the ledger. */
    private void deal(Settlement s, Good good, int units, long pence) {
        long[] stock = s.market().stock().toArray();
        long[] price = s.market().price().toArray();
        int i = good.index();
        stock[i] += units * Market.UNIT;
        price[i] = Prices.of(good, s.population(), s.market().demand().get(good), stock[i]);
        state.put(s.withTrade(s.purse() + pence, new Market(GoodVector.of(stock), s.market().demand(), GoodVector.of(price))));
        balance(pence);
    }

    private CommandResult pay(SettlementId to, long pence) {
        Settlement s = state.settlements().get(to);
        if (s == null || s.ruined()) {
            return new CommandResult.Rejected("No such settlement: " + to);
        }
        if (s.purse() + pence < 0) {
            return new CommandResult.Rejected(s.name() + " cannot afford it");
        }
        state.put(s.withTrade(s.purse() + pence, s.market()));
        balance(pence);
        return new CommandResult.Accepted();
    }

    /** Coin in a traveller's pocket is not in circulation. */
    private void balance(long pence) {
        state.setMoney(pence >= 0 ? state.money().mint(pence) : state.money().retire(-pence));
    }

    private CommandResult transfer(StrategicCommand.TransferHolding c) {
        Settlement s = state.settlements().get(c.settlement());
        Clan to = state.clans().get(c.newOwner());
        if (s == null || s.ruined()) {
            return new CommandResult.Rejected("No such settlement: " + c.settlement());
        }
        if (to == null || to.extinct()) {
            return new CommandResult.Rejected("No such clan: " + c.newOwner());
        }
        if (s.owner().equals(to.id())) {
            return new CommandResult.Rejected(to.name() + " already holds " + s.name());
        }
        if (!state.kingdomOf(s).equals(to.kingdom()) && state.holdings(state.kingdomOf(s)).size() == 1) {
            return new CommandResult.Rejected(s.name() + " is the realm's last holding");
        }
        houses.transfer(s.id(), to.id());
        return new CommandResult.Accepted();
    }
}
