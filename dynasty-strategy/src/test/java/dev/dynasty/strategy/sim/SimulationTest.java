package dev.dynasty.strategy.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.ShrinkingMode;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

class SimulationTest {
    /** Whatever a player or AI orders, no coin or goods appear from nowhere, checked after every single day. */
    @Property(tries = 12, shrinking = ShrinkingMode.OFF)
    void invariantsHoldEveryDayUnderRandomCommands(@ForAll long seed,
                                                   @ForAll @Size(40) List<@IntRange(min = 0, max = 100_000) Integer> choices) {
        invariantsHoldEveryDay(seed, choices);
    }

    /** A sample from the test above: on day 380 a lord loses the last of their land on the way to a host. */
    @Test
    void whoeverLosesTheirLandOnTheWayToAHostStillComes() {
        invariantsHoldEveryDay(-213, List.of(23334, 44114, 179, 488, 167, 10, 348, 3, 28, 13, 87, 12, 8435, 998, 43, 21, 307, 789, 797, 4,
                141, 211, 348, 84834, 3668, 27, 37, 127, 276, 44, 1005, 29722, 275, 346, 10207, 13, 819, 25785, 83841, 76435));
    }

    /** On day 111 a besieged place changes hands while its besiegers face an army that has come to its rescue. */
    @Test
    void besiegersFightTheirBattleEvenIfThePlaceIsGone() {
        invariantsHoldEveryDay(2668288609L, List.of(38, 91222, 407, 2441, 388, 24, 1862, 16836, 428, 0, 24722, 65980));
    }

    /** Every tenth day a holding changes hands or its taxes, by the next of the choices. */
    private static void invariantsHoldEveryDay(long seed, List<Integer> choices) {
        Simulation sim = Worlds.create(Worlds.small(seed));
        for (int day = 0; day < 10 * choices.size(); day++) {
            if (day % 10 == 0) {
                int c = choices.get(day / 10);
                SettlementId target = new SettlementId(c % sim.map().sites().size());
                if (c % 3 == 0) {
                    sim.apply(new StrategicCommand.TransferHolding(target, new ClanId(c / 7 % (sim.state().clans().size() + 1))));
                } else {
                    sim.apply(new StrategicCommand.SetTaxPolicy(target, TaxPolicy.values()[c / 5 % 3]));
                }
            }
            sim.advance(CampaignDate.HOURS_PER_DAY);
            assertEquals(List.of(), Invariants.violations(sim.state()), "seed " + seed + " day " + day);
        }
    }

    @Test
    void economyRunsOnlyAtMidnight() {
        Simulation sim = Worlds.create(Worlds.small(3));
        List<Settlement> before = List.copyOf(sim.state().settlements().values());
        sim.advance(23);
        assertEquals(before, List.copyOf(sim.state().settlements().values()));
        assertEquals(0, sim.state().day());
        sim.advance(1);
        assertEquals(1, sim.state().day());
        assertFalse(before.equals(List.copyOf(sim.state().settlements().values())));
        assertThrows(IllegalArgumentException.class, () -> sim.advance(-1));
    }

    @Test
    void heavyTaxesCostLoyaltyAndLightTaxesEarnIt() {
        double[] loyalty = new double[3];
        for (TaxPolicy p : TaxPolicy.values()) {
            Simulation sim = Worlds.create(Worlds.small(3));
            sim.state().settlements().keySet().forEach(s -> sim.apply(new StrategicCommand.SetTaxPolicy(s, p)));
            sim.advance(CampaignDate.TICKS_PER_YEAR);
            loyalty[p.ordinal()] = sim.state().settlements().values().stream().filter(s -> !s.ruined())
                    .mapToDouble(Settlement::loyalty).average().orElseThrow();
        }
        assertTrue(loyalty[0] > loyalty[1] + 3 && loyalty[1] > loyalty[2] + 5, java.util.Arrays.toString(loyalty));
    }

    @Test
    void transfersMoveLandAndReseatTheCapital() {
        Simulation sim = Worlds.create(Worlds.small(3));
        Kingdom loser = sim.state().standingKingdoms().get(0);
        Clan winner = sim.state().clansOf(sim.state().standingKingdoms().get(1).id()).get(0);
        assertTrue(sim.apply(new StrategicCommand.TransferHolding(loser.capital(), winner.id())).accepted());
        assertEquals(winner.id(), sim.state().settlements().get(loser.capital()).owner());
        assertFalse(sim.state().kingdoms().get(loser.id()).capital().equals(loser.capital()));
        assertFalse(sim.apply(new StrategicCommand.TransferHolding(loser.capital(), winner.id())).accepted(), "already held");
        assertFalse(sim.apply(new StrategicCommand.TransferHolding(loser.capital(), new ClanId(9999))).accepted());
        assertFalse(sim.apply(new StrategicCommand.SetTaxPolicy(new SettlementId(9999), TaxPolicy.HEAVY)).accepted());
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }

    @Test
    void aRealmKeepsItsLastHolding() {
        Simulation sim = Worlds.create(Worlds.small(3));
        Kingdom loser = sim.state().standingKingdoms().get(0);
        Clan winner = sim.state().clansOf(sim.state().standingKingdoms().get(1).id()).get(0);
        List<Settlement> land = sim.state().holdings(loser.id());
        long accepted = land.stream().filter(s -> sim.apply(new StrategicCommand.TransferHolding(s.id(), winner.id())).accepted())
                .count();
        assertEquals(land.size() - 1, accepted);
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }

    @Test
    void newChronicleEntriesArePostedOnce() {
        List<ChronicleEntry> heard = new ArrayList<>();
        SimpleEventBus bus = new SimpleEventBus();
        bus.subscribe(ChronicleEntry.class, (e, c) -> heard.add(e));
        Simulation sim = Simulation.create(Worlds.small(3), Worlds.CONTENT, bus);
        int history = sim.state().chronicle().size();
        sim.advance(15 * CampaignDate.TICKS_PER_YEAR);
        assertFalse(heard.isEmpty());
        assertEquals(sim.state().chronicle().subList(history, sim.state().chronicle().size()), heard);
    }

    @Test
    void everyChronicleKindHasAMatchingSentence() {
        for (ChronicleKind k : ChronicleKind.values()) {
            List<String> args = IntStream.range(0, k.arguments()).mapToObj(i -> "<" + i + ">").toList();
            String text = new ChronicleEntry(0, k, args).describe(Worlds.CONTENT);
            assertFalse(text.contains("{"), text);
            args.forEach(a -> assertTrue(text.contains(a), k + " drops argument " + a));
        }
    }
}
