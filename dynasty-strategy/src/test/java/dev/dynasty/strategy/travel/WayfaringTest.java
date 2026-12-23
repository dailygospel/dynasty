package dev.dynasty.strategy.travel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WayfaringTest {
    private final Simulation sim = Worlds.create(Worlds.small(4));

    @Test
    void lordsTravelTheRoadsAtAWalkingPace() {
        assertFalse(sim.state().parties().isEmpty());
        Set<SettlementId> seen = new HashSet<>();
        for (int hour = 0; hour < 20 * 24; hour++) {
            var before = sim.state().parties();
            var was = new java.util.TreeMap<>(before);
            sim.advance(1);
            for (Party p : sim.state().parties().values()) {
                Party old = was.get(p.leader());
                if (old != null) {
                    double[] a = old.position(sim.map(), 0);
                    double[] b = p.position(sim.map(), 0);
                    assertTrue(Math.hypot(a[0] - b[0], a[1] - b[1]) < Wayfaring.PACE + 40, old + " jumped to " + p);
                }
                if (!p.marching()) {
                    seen.add(p.at());
                }
            }
        }
        assertTrue(seen.size() > sim.state().parties().size(), "lords visited only " + seen);
    }

    @Test
    void nobodyMarchesAtNight() {
        sim.advance(3 * CampaignDate.HOURS_PER_DAY + 21);
        var evening = java.util.Map.copyOf(sim.state().parties());
        sim.advance(6);
        sim.state().parties().forEach((k, p) -> assertEquals(evening.get(k).along(), p.along()));
    }

    @Test
    void aBeatenCampStaysQuietAndThenFillsAgain() {
        int camp = sim.state().outlaws().firstKey();
        assertTrue(sim.apply(new StrategicCommand.StrikeOutlaws(camp, 99)).accepted());
        assertEquals(0, sim.state().outlaws().get(camp).strength());
        assertFalse(sim.apply(new StrategicCommand.StrikeOutlaws(camp, 1)).accepted());
        sim.advance(4 * CampaignDate.HOURS_PER_DAY);
        assertEquals(0, sim.state().outlaws().get(camp).strength());
        boolean back = false;
        for (int day = 0; day < 60 && !back; day++) {
            sim.advance(CampaignDate.HOURS_PER_DAY);
            back = sim.state().outlaws().get(camp).strength() > 0;
        }
        assertTrue(back);
    }

    @Test
    void routesFollowRoadsAllTheWay() {
        SettlementId a = sim.map().sites().get(0).id();
        for (var s : sim.map().sites()) {
            List<SettlementId> route = Wayfaring.route(sim.map(), a, s.id());
            SettlementId at = a;
            for (SettlementId next : route) {
                Wayfaring.road(sim.map(), at, next);
                at = next;
            }
            assertEquals(s.id(), at);
        }
    }
}
