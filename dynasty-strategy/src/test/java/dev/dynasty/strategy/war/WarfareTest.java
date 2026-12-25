package dev.dynasty.strategy.war;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.Terrain;
import dev.dynasty.content.TroopKind;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class WarfareTest {
    private static final DynastyId HOME = DynastyId.of("ostrane");

    /** Advances by the hour until something is so, checking the world on the way. */
    private static void until(Simulation sim, int days, Predicate<Simulation> so) {
        for (int h = 0; h < days * 24; h++) {
            if (so.test(sim)) {
                return;
            }
            sim.advance(1);
            assertEquals(List.of(), Invariants.violations(sim.state()), "day " + sim.state().day());
        }
        assertTrue(so.test(sim), "it never happened in " + days + " days");
    }

    @Test
    void theFirstWarIsNotLongInComingAndConcernsHome() {
        // Worlds in which history has left the people of the first village a crown of their own; in one of four it has not.
        for (long seed : new long[] {1, 3, 9}) {
            Simulation sim = Worlds.create(CampaignSettings.standard(seed));
            until(sim, 5, s -> !s.state().wars().isEmpty());
            War w = sim.state().wars().values().iterator().next();
            Map<?, Kingdom> k = sim.state().kingdoms();
            assertTrue(k.get(w.attacker()).culture().equals(HOME) || k.get(w.defender()).culture().equals(HOME), "seed " + seed);
        }
    }

    @Test
    void hostsGatherMarchMeetFightAndGoHome() {
        Simulation sim = Worlds.create(CampaignSettings.standard(2));
        until(sim, 6, s -> s.state().hosts().size() == 2);
        for (Host h : sim.state().hosts().values()) {
            assertEquals(Host.Stage.GATHERING, h.stage());
            assertTrue(h.called().size() >= 50 && h.called().size() <= 400, "a host of " + h.called().men());
            assertTrue(h.called().of(TroopKind.LEVY) > 0 && h.called().of(TroopKind.FOOTMAN) > 0 && h.called().of(TroopKind.BOWMAN) > 0);
        }
        until(sim, 12, s -> !s.state().battles().isEmpty());
        Battle b = sim.state().battles().values().iterator().next();
        assertTrue(b.at() >= sim.clock().tick() + Warfare.FACING - 1, "no time to get there");
        assertTrue(b.at() % 24 >= 8 && b.at() % 24 <= 15, "a battle at night");
        assertFalse(List.of(Terrain.OCEAN, Terrain.LAKE).contains(sim.map().terrainAt(b.x(), b.z())));
        Host attacker = sim.state().hosts().get(b.attacker());
        Host defender = sim.state().hosts().get(b.defender());
        double[] at = Warfare.position(sim.state(), sim.map(), attacker, 0);
        double[] across = Warfare.position(sim.state(), sim.map(), defender, 0);
        assertEquals(80, Math.hypot(at[0] - across[0], at[1] - across[1]), 0.01);
        int before = attacker.troops().size() + defender.troops().size();
        until(sim, 2, s -> s.state().battles().isEmpty());
        Aftermath a = sim.state().aftermaths().getLast();
        assertEquals(before, a.winners() + a.losers());
        assertTrue(a.winnersDead() + a.losersDead() > 0);
        assertTrue(sim.state().chronicle().stream().anyMatch(e -> e.kind() == ChronicleKind.BATTLE_WON));
        // The losers go home; the winners too, unless they have come for more.
        Host beaten = sim.state().hosts().get(a.winner().equals(attacker.crown()) ? b.defender() : b.attacker());
        assertEquals(Host.Stage.HOMEWARD, beaten.stage());
        until(sim, 25, s -> !s.state().hosts().containsKey(b.attacker()) && !s.state().hosts().containsKey(b.defender()));
        // Everybody is back on the road on their own account.
        for (Contingent c : attacker.contingents()) {
            assertTrue(sim.state().parties().containsKey(c.lord()) || sim.state().isCalled(c.lord()) || !sim.state().lords().get(c.lord()).alive());
        }
    }

    @Test
    void aBattleWaitsForWhoeverPlaysItAndTakesTheirWordForHowItWent() {
        Simulation sim = Worlds.create(CampaignSettings.standard(3));
        until(sim, 12, s -> !s.state().battles().isEmpty());
        Battle b = sim.state().battles().values().iterator().next();
        assertTrue(sim.apply(new StrategicCommand.HoldBattle(b.id(), b.at() + 30)).accepted());
        sim.advance(b.at() + 20 - sim.clock().tick());
        assertTrue(sim.state().battles().containsKey(b.id()), "it was decided without them");
        Host attacker = sim.state().hosts().get(b.attacker());
        Host defender = sim.state().hosts().get(b.defender());
        Roster lost = attacker.troops().part(attacker.troops().size() * 2 / 3);
        Roster cheap = new Roster(Map.of(TroopKind.LEVY, 3));
        assertTrue(sim.apply(new StrategicCommand.ConcludeBattle(b.id(), new Toll(false, lost, cheap))).accepted());
        assertFalse(sim.apply(new StrategicCommand.ConcludeBattle(b.id(), new Toll(true, lost, cheap))).accepted());
        Aftermath a = sim.state().aftermaths().getLast();
        assertEquals(defender.crown(), a.winner());
        assertEquals(lost.size(), a.losersDead());
        assertEquals(3, a.winnersDead());
        assertEquals(attacker.troops().minus(lost), sim.state().hosts().get(attacker.id()).troops());
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }

    @Test
    void warsEnd() {
        Simulation sim = Worlds.create(CampaignSettings.standard(1));
        until(sim, 5, s -> !s.state().wars().isEmpty());
        War w = sim.state().wars().values().iterator().next();
        until(sim, 80, s -> !s.state().wars().containsKey(w.pair()) || !s.state().wars().get(w.pair()).open());
        until(sim, 40, s -> !s.state().wars().containsKey(w.pair()) || s.state().wars().get(w.pair()).open());
    }

    @Test
    void aCrownCanBeProvokedOnce() {
        Simulation sim = Worlds.create(CampaignSettings.standard(7));
        var crown = sim.state().standingKingdoms().getFirst().id();
        assertTrue(sim.apply(new StrategicCommand.Provoke(crown)).accepted());
        assertFalse(sim.apply(new StrategicCommand.Provoke(crown)).accepted());
        assertEquals(1, sim.state().wars().values().stream().filter(w -> w.open() && w.involves(crown)).count());
    }

    @Test
    void rostersShareOutEverybodyOnce() {
        Map<TroopKind, Double> weights = new TreeMap<>(Map.of(TroopKind.LEVY, 1.0, TroopKind.BOWMAN, 0.7, TroopKind.LANCER, 0.11));
        for (int n = 0; n < 60; n++) {
            Roster r = Roster.share(weights, n);
            assertEquals(n, r.size());
            assertEquals(n / 2, r.part(n / 2).size());
            assertEquals(n - n / 2, r.minus(r.part(n / 2)).size());
        }
    }
}
