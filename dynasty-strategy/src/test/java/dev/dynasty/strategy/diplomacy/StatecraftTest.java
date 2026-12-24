package dev.dynasty.strategy.diplomacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.sim.CommandResult;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatecraftTest {
    private final Simulation sim = Worlds.create(CampaignSettings.standard(4));

    @Test
    void everyDecisionIsTheSumOfItsReasons() {
        for (Kingdom a : sim.state().standingKingdoms()) {
            for (Kingdom b : sim.state().standingKingdoms()) {
                if (a != b) {
                    for (Proposal p : Proposal.values()) {
                        Evaluation e = sim.statecraft().weigh(sim.state(), a.id(), b.id(), p);
                        assertFalse(e.reasons().isEmpty());
                        assertEquals(e.utility(), e.reasons().stream().mapToDouble(Evaluation.Reason::weight).sum(), 0.4, "small reasons are left out, not large ones");
                        for (int i = 1; i < e.reasons().size(); i++) {
                            assertTrue(Math.abs(e.reasons().get(i - 1).weight()) >= Math.abs(e.reasons().get(i).weight()));
                        }
                    }
                }
            }
        }
    }

    @Test
    void counselIsHeededOrRefusedWithAReason() {
        int heeded = 0;
        int refused = 0;
        for (Kingdom a : sim.state().standingKingdoms()) {
            for (Kingdom b : sim.state().standingKingdoms()) {
                for (Proposal p : List.of(Proposal.TRADE, Proposal.PACT, Proposal.ALLIANCE)) {
                    if (a == b) {
                        continue;
                    }
                    CommandResult r = sim.apply(new StrategicCommand.Counsel(a.id(), b.id(), p));
                    if (r instanceof CommandResult.Rejected no) {
                        assertTrue(no.reason().matches("(ours|theirs):[a-z_]+"), no.reason());
                        refused++;
                    } else {
                        assertTrue(sim.state().treaty(a.id(), b.id(), Treaty.Kind.valueOf(p.name())).isPresent());
                        heeded++;
                    }
                }
            }
        }
        assertTrue(heeded > 0 && refused > 0, heeded + " heeded, " + refused + " refused");
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }

    @Test
    void nobodyFightsOverABorderTheyDoNotHaveOrMakesPeaceWithoutAWar() {
        List<Kingdom> all = sim.state().standingKingdoms();
        for (Kingdom a : all) {
            for (Kingdom b : all) {
                if (a != b) {
                    assertFalse(sim.statecraft().weigh(sim.state(), a.id(), b.id(), Proposal.PEACE).accepts());
                    if (!sim.statecraft().neighbours(sim.state(), a.id(), b.id())) {
                        assertFalse(sim.statecraft().weigh(sim.state(), a.id(), b.id(), Proposal.WAR).accepts());
                    }
                }
            }
        }
    }

    @Test
    void treatiesLapseAndAlliesKeepTheirWord() {
        sim.advance(24L * 112 * 6);
        assertEquals(List.of(), Invariants.violations(sim.state()));
        for (Treaty t : sim.state().treaties()) {
            assertTrue(t.until() > sim.state().day());
            for (KingdomId k : List.of(t.pair().a(), t.pair().b())) {
                assertFalse(sim.state().kingdoms().get(k).fallen());
            }
            assertFalse(sim.state().wars().containsKey(t.pair()) && sim.state().wars().get(t.pair()).open());
        }
        assertTrue(sim.state().relations().keySet().stream().allMatch(p -> p.equals(KingdomPair.of(p.b(), p.a()))));
    }
}
