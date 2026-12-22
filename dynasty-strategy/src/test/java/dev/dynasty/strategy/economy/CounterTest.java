package dev.dynasty.strategy.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.Good;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.List;
import org.junit.jupiter.api.Test;

class CounterTest {
    private final Simulation sim = Worlds.create(Worlds.small(4));
    private final Good cloth = Worlds.CONTENT.good(DynastyId.of("cloth")).orElseThrow();

    private Settlement town() {
        return sim.state().settlements().values().stream().filter(s -> !s.ruined() && s.type() == SettlementType.TOWN).findFirst().orElseThrow();
    }

    @Test
    void buyingRaisesThePriceAndNeverPays() {
        Settlement before = town();
        Counter.Deal one = Counter.buy(before, cloth, 1);
        Counter.Deal many = Counter.buy(before, cloth, 10);
        assertEquals(10, many.units());
        assertTrue(many.pence() >= 10 * one.pence());
        assertTrue(sim.apply(new StrategicCommand.Buy(before.id(), cloth.id(), 10, many.pence())).accepted());
        Settlement after = town();
        assertEquals(before.purse() + many.pence(), after.purse());
        assertTrue(after.market().price().get(cloth) >= before.market().price().get(cloth));
        assertTrue(Counter.sell(after, cloth, 10).pence() < many.pence(), "money for nothing");
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }

    @Test
    void aDealIsRefusedRatherThanChanged() {
        Settlement t = town();
        Counter.Deal deal = Counter.buy(t, cloth, 3);
        assertFalse(sim.apply(new StrategicCommand.Buy(t.id(), cloth.id(), 3, deal.pence() - 1)).accepted());
        assertFalse(sim.apply(new StrategicCommand.Buy(t.id(), cloth.id(), 100_000_000, Long.MAX_VALUE)).accepted());
        assertFalse(sim.apply(new StrategicCommand.Sell(t.id(), cloth.id(), 1, t.purse())).accepted());
        assertFalse(sim.apply(new StrategicCommand.Buy(t.id(), cloth.id(), -3, 1000)).accepted());
        assertEquals(t, town());
    }

    @Test
    void sellingPaysFromTheTownsPurse() {
        Settlement t = town();
        Counter.Deal deal = Counter.sell(t, cloth, 5);
        assertTrue(sim.apply(new StrategicCommand.Sell(t.id(), cloth.id(), 5, deal.pence())).accepted());
        assertEquals(t.purse() - deal.pence(), town().purse());
        assertTrue(sim.apply(new StrategicCommand.Spend(t.id(), 500)).accepted());
        assertTrue(sim.apply(new StrategicCommand.Reward(t.id(), 200)).accepted());
        assertFalse(sim.apply(new StrategicCommand.Reward(t.id(), Long.MAX_VALUE / 2)).accepted());
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }
}
