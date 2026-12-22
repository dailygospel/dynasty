package dev.dynasty.strategy.sim;

import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.EventBus;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.core.time.GameClock;
import dev.dynasty.core.time.MutableGameClock;
import dev.dynasty.strategy.economy.EconomySystem;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Houses;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Genesis;

/**
 * Default {@link StrategicWorld}. Each tick runs in the order documented in SYSTEMS.md §1: clock, economy and noble
 * lives (daily, at midnight), then events. All state is in the clock and {@link WorldState}; daily randomness is derived
 * from the seed and the date. So saving and loading at any tick cannot change what happens next.
 */
public final class Simulation implements StrategicWorld {
    private final ContinentMap map;
    private final WorldState state;
    private final MutableGameClock clock;
    private final EconomySystem economy;
    private final Houses houses;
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
        this.economy = new EconomySystem(content, map, streams);
        this.houses = new Houses(content, state);
        this.events = events;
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
                economy.day(state);
                houses.birthdays(streams.stream("houses/day", state.day()));
            }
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
        };
        return r;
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
