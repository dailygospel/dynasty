package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.worldgen.SettlementType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Whoever storms a place finds a gate, and walls to put a ladder against. */
class CurtainTest {
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 9, 27, 101})
    void everyWalledPlaceCanBeStormedFromAnySide(long seed) {
        int walled = 0;
        for (SitePlan plan : Worlds.land(seed).plans()) {
            boolean gated = plan.pieces().stream().anyMatch(p -> p.blueprint().function().equals("gate"));
            for (int s = 0; s < 4; s++) {
                Curtain c = Curtain.facing(plan, -SiteFrame.DX[s], -SiteFrame.DZ[s]);
                assertEquals(gated, c != null);
                if (c == null) {
                    continue;
                }
                walled++;
                String where = seed + " " + plan.info().site().id() + " " + c.gate().blueprint().id() + " " + c.x() + " " + c.z();
                // The way in leads towards the middle of the place, and the gate is where its step is.
                double mid = c.v(plan.info().site().x(), plan.info().site().z());
                assertTrue(mid > 15, where);
                assertEquals(0, c.u(c.gate().doorX() + 0.5, c.gate().doorZ() + 0.5), 0.01, where);
                assertEquals(-c.out() - 0.5, c.v(c.gate().doorX() + 0.5, c.gate().doorZ() + 0.5), 0.01, where);
                assertEquals(3, c.u(c.x(3, 8), c.z(3, 8)), 1e-9);
                assertEquals(8, c.v(c.x(3, 8), c.z(3, 8)), 1e-9);
                // Some gates stand right beside a tower.
                assertTrue(!c.left().isEmpty() || !c.right().isEmpty(), "no walls beside " + where);
                assertTrue(c.out() >= 1 && c.out() <= 6, where);
                for (SitePlan.Piece p : c.left()) {
                    assertTrue(Math.abs(p.y() - c.gate().y()) <= 1, "stairs in the wall of " + where);
                }
                if (plan.info().site().type() == SettlementType.CASTLE && c.gate().blueprint().id().contains("bastion")) {
                    assertEquals(12, c.high(), where);
                }
                int sides = (c.left().isEmpty() ? 0 : 1) + (c.right().isEmpty() ? 0 : 1);
                assertEquals(c.high() > 0 ? sides : 0, c.stretches().size(), where);
                double at = c.weak();
                assertTrue(Math.abs(at) > c.towers() + 3 && !c.breach().isEmpty() && c.breach().size() <= 4, where);
            }
        }
        assertTrue(walled > 8, "only " + walled);
    }
}
