package dev.dynasty.strategy.war;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class SiegesTest {
    private static void until(Simulation sim, int days, Predicate<Simulation> so) {
        for (int i = 0; i < days * 24; i++) {
            if (so.test(sim)) {
                return;
            }
            sim.advance(1);
            assertEquals(List.of(), Invariants.violations(sim.state()), "day " + sim.state().day());
        }
        assertTrue(so.test(sim), "it never happened in " + days + " days");
    }

    private static Simulation besieged(long seed) {
        Simulation sim = Worlds.create(CampaignSettings.standard(seed));
        until(sim, 224, s -> !s.state().sieges().isEmpty());
        return sim;
    }

    private static Battle assault(Simulation sim) {
        return sim.state().battles().values().stream().filter(Battle::assault).findFirst().orElse(null);
    }

    @Test
    void besiegersBuildAndBatterWhileThoseInsideEat() {
        Simulation sim = besieged(1);
        Siege g = sim.state().sieges().values().iterator().next();
        assertNotEquals(SettlementType.VILLAGE, sim.state().settlements().get(g.at()).type());
        assertEquals(Host.Stage.BESIEGING, sim.state().hosts().get(g.host()).stage());
        assertTrue(sim.state().chronicle().stream().anyMatch(e -> e.kind() == ChronicleKind.SIEGE_LAID));
        until(sim, 4, s -> s.state().sieges().get(g.at()) == null || s.state().sieges().get(g.at()).bombards());
        Siege later = sim.state().sieges().get(g.at());
        if (later != null) {
            assertTrue(later.works() > g.works() && later.food() < g.food() && later.wall() <= 1);
        }
        until(sim, 25, s -> !s.state().sieges().containsKey(g.at()));
    }

    @Test
    void stormedWallsChangeHandsAndStayBrokenUntilTheMasonsArePaid() {
        Simulation sim = Worlds.create(CampaignSettings.standard(2));
        until(sim, 400, s -> assault(s) != null);
        Battle b = assault(sim);
        Host garrison = sim.state().hosts().get(b.defender());
        Host storming = sim.state().hosts().get(b.attacker());
        assertTrue(garrison.garrison());
        assertEquals(b.near(), garrison.at());
        Settlement before = sim.state().settlements().get(b.near());
        assertTrue(garrison.troops().size() >= before.garrison());
        Roster some = storming.troops().part(5);
        assertTrue(sim.apply(new StrategicCommand.ConcludeBattle(b.id(), new Toll(true, some, garrison.troops().part(garrison.troops().size() / 2)))).accepted());
        assertEquals(List.of(), Invariants.violations(sim.state()));
        Settlement after = sim.state().settlements().get(b.near());
        assertEquals(storming.crown(), sim.state().kingdomOf(after));
        assertTrue(after.garrison() < 20 && after.loyalty() < before.loyalty() + 0.01);
        assertTrue(sim.state().scars().get(b.near()).gate());
        assertFalse(sim.state().sieges().containsKey(b.near()));
        assertTrue(sim.state().aftermaths().getLast().assault());
        until(sim, 80, s -> !s.state().scars().containsKey(b.near()) || s.state().sieges().containsKey(b.near()));
    }

    @Test
    void whoIsThrownBackTriesAgainOrGoesHome() {
        Simulation sim = Worlds.create(CampaignSettings.standard(2));
        until(sim, 400, s -> assault(s) != null);
        Battle b = assault(sim);
        Host storming = sim.state().hosts().get(b.attacker());
        Host garrison = sim.state().hosts().get(b.defender());
        assertTrue(sim.apply(new StrategicCommand.ConcludeBattle(b.id(), new Toll(false, storming.troops().part(storming.troops().size() / 3), garrison.troops().part(6)))).accepted());
        assertEquals(List.of(), Invariants.violations(sim.state()));
        assertEquals(garrison.crown(), sim.state().kingdomOf(sim.state().settlements().get(b.near())));
        assertEquals(1, sim.state().sieges().get(b.near()).storms());
        assertTrue(sim.state().chronicle().stream().anyMatch(e -> e.kind() == ChronicleKind.ASSAULT_REPELLED));
        until(sim, 25, s -> !s.state().sieges().containsKey(b.near()));
    }
}
