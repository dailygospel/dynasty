package dev.dynasty.combat.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.CombatContent;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorksTest {
    private static final CombatContent CONTENT = CombatContent.loadBundled();

    private static List<Recruit> people(int foot, int bows) {
        return BattleLab.host("footman:2:" + foot + ",archer:2:" + bows);
    }

    private static Meadow storm(int host, int garrison, boolean castle, long seed) {
        return new Meadow(CONTENT, people(host * 4 / 5, host / 5), people(garrison * 2 / 3, garrison / 3), new int[] {8, 8}, new double[] {0.5, 0.5}, seed,
                castle ? Meadow.Walls.castle(host, false) : Meadow.Walls.town(host, false));
    }

    @Test
    void manyTakeWallsAndFewDoNot() {
        assertEquals(0, storm(120, 40, true, 1).fight());
        assertEquals(0, storm(120, 40, false, 2).fight());
        assertEquals(1, storm(40, 70, true, 3).fight());
    }

    @Test
    void theSameNumbersFightTheSameAssault() {
        Meadow a = storm(70, 45, true, 5);
        Meadow b = storm(70, 45, true, 5);
        assertEquals(a.fight(), b.fight());
        assertEquals(a.ticks(), b.ticks());
        assertEquals(a.fallen(0), b.fallen(0));
        assertEquals(a.fallen(1), b.fallen(1));
    }

    @Test
    void theWayInIsOverTheWallOrThroughTheGateAndNotThroughStone() {
        Meadow m = storm(110, 45, true, 7);
        Works w = m.field().works();
        assertEquals(1, w.gate());
        assertFalse(w.opened());
        int climbed = 0;
        int most = 0;
        double before = 1;
        while (m.field().winner() < 0 && m.ticks() < 8000) {
            m.tick();
            assertTrue(w.gate() <= before, "gates do not mend themselves");
            before = w.gate();
            for (Soldier s : m.field().everybody()) {
                if (!s.up()) {
                    continue;
                }
                double u = w.u(s.x(), s.z());
                double v = w.v(s.x(), s.z());
                climbed += s.climbs() ? 1 : 0;
                if (!s.aloft() && !s.climbs() && v > 0.01 && v < w.wall().thick() - 0.01) {
                    assertTrue(Math.abs(u) <= w.wall().gateHalf() + 0.4 && w.opened(), s + " stands in the wall at " + u + ", " + v + " after " + m.ticks());
                }
                if (s.side() == 0 && !s.aloft() && !s.climbs() && v > w.wall().thick() + 2) {
                    most++;
                }
            }
        }
        assertTrue(climbed > 100, "nobody climbed");
        assertTrue(most > 100, "nobody got in");
        assertEquals(0, m.field().winner());
    }

    @Test
    void aRamThatNobodyPushesStaysWhereItIs() {
        Meadow m = storm(60, 40, true, 9);
        Works.Engine ram = m.field().works().engines().getFirst();
        assertEquals(Works.Kind.GATE, ram.kind());
        double at = ram.v();
        for (int i = 0; i < 400; i++) {
            m.tick();
        }
        assertTrue(ram.v() > at + 5 && ram.crew() > 0, "at " + ram.v() + " with " + ram.crew());
        m.field().force(0).groups().forEach(g -> g.members().forEach(Soldier::fall));
        double then = ram.v();
        m.tick();
        m.tick();
        assertEquals(then, ram.v(), 1e-9);
    }
}
