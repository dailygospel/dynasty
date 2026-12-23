package dev.dynasty.combat.battle;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.CombatContent;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Whole battles on a meadow: they end, for reasons a soldier would understand. */
class BattleTest {
    private static final CombatContent CONTENT = CombatContent.loadBundled();
    private static final int[] SKILL = {8, 8};
    private static final double[] BOLD = {0.5, 0.5};

    private static Meadow meet(String one, String two, long seed) {
        return new Meadow(CONTENT, BattleLab.host(one), BattleLab.host(two), SKILL, BOLD, seed);
    }

    private static int wins(String one, String two, int fights) {
        int n = 0;
        for (int i = 0; i < fights; i++) {
            n += meet(one, two, 700 + i).fight() == 0 ? 1 : 0;
        }
        return n;
    }

    @Test
    void aHundredAgainstAHundredFightToTheEnd() {
        String host = "footman:1:60,archer:1:25,ostrane_knight:2:15";
        Meadow m = meet(host, host, 1);
        int w = m.fight();
        assertTrue(w == 0 || w == 1, "somebody wins");
        assertTrue(m.ticks() < Meadow.LIMIT, "after " + m.ticks() + " ticks");
        assertTrue(m.ticks() > 600, "and not at once");
        assertTrue(m.field().force(1 - w).routed(), "the others have given up");
        assertTrue(m.fallen(1 - w) < 100, "before the last of them fell");
        assertTrue(m.fallen(w) > 5, "and it was not for nothing");
    }

    @Test
    void courageRunsOutWithWhoeverRuns() {
        String host = "footman:1:60,archer:1:25,ostrane_knight:2:15";
        for (int seed = 0; seed < 4; seed++) {
            Meadow m = meet(host, host, seed);
            double[] last = {1, 1};
            while (!m.field().decided() && m.ticks() < Meadow.LIMIT) {
                assertTrue(m.ticks() > 20 || m.field().courage(0) > 0.99 && m.field().courage(1) > 0.99, "nobody has a reason to run yet");
                last = new double[] {m.field().courage(0), m.field().courage(1)};
                m.tick();
            }
            int beaten = m.field().force(0).routed() ? 0 : 1;
            assertEquals(0, m.field().courage(beaten));
            assertTrue(last[beaten] < 0.2, "they ran with a courage of " + last[beaten]);
            assertTrue(m.field().courage(1 - beaten) > last[beaten], "the winners had more of it");
        }
    }

    @Test
    void theSameNumberTellsTheSameStory() {
        String a = "footman:1:20,ostrane_lancer:3:6";
        String b = "vaelmark_bondi:1:24,archer:1:8";
        Meadow one = meet(a, b, 42);
        Meadow two = meet(a, b, 42);
        assertEquals(one.fight(), two.fight());
        assertEquals(one.ticks(), two.ticks());
        assertArrayEquals(new int[] {one.fallen(0), one.fallen(1)}, new int[] {two.fallen(0), two.fallen(1)});
    }

    /** Those who run away count until they are gone. */
    @Test
    void neverMoreThanAHundredAndFiftyStandOnTheField() {
        Meadow m = meet("footman:1:160", "footman:1:120,archer:1:40", 5);
        Field f = m.field();
        assertTrue(f.force(0).reserve() > 0 && f.force(1).reserve() > 0, "both keep a reserve");
        int most = 0;
        int before = f.force(0).reserve();
        boolean came = false;
        while (f.winner() < 0 && m.ticks() < Meadow.LIMIT) {
            m.tick();
            int up = 0;
            for (Soldier s : f.everybody()) {
                up += s.up() ? 1 : 0;
            }
            most = Math.max(most, up);
            came |= f.force(0).reserve() < before;
        }
        assertTrue(most <= Field.CROWD, most + " at once");
        assertTrue(most > 130, "but not many fewer: " + most);
        assertTrue(came, "the reserve is called");
        assertTrue(f.winner() >= 0);
    }

    @Test
    void theFieldIsSharedByWeight() {
        assertArrayEquals(new int[] {30, 40}, Field.room(30, 40));
        assertArrayEquals(new int[] {75, 75}, Field.room(400, 400));
        int[] uneven = Field.room(400, 100);
        assertEquals(Field.CROWD, uneven[0] + uneven[1]);
        assertTrue(uneven[0] > uneven[1] && uneven[1] >= 50, "the smaller host is not crowded out: " + uneven[1]);
        assertArrayEquals(new int[] {130, 20}, Field.room(900, 20));
    }

    @Test
    void numbersAndTrainingCount() {
        assertTrue(wins("footman:1:36", "footman:1:20", 12) >= 11, "nearly twice as many win");
        assertTrue(wins("ostrane_knight:3:24", "footman:1:24", 12) >= 10, "guards beat peasants");
    }

    @Test
    void ridersSweepAwayArchersWhoStandAlone() {
        assertTrue(wins("ostrane_lancer:3:12", "archer:1:24", 10) >= 8);
    }

    @Test
    void someDaysAreBetterThanOthersAndWordsHelp() {
        String host = "footman:1:20";
        double worst = 9;
        double best = 0;
        int plain = 0;
        int cheered = 0;
        for (int seed = 0; seed < 60; seed++) {
            Meadow m = meet(host, host, seed);
            worst = Math.min(worst, m.field().force(0).spirit());
            best = Math.max(best, m.field().force(0).spirit());
            plain += m.fight() == 0 ? 1 : 0;
            Meadow again = meet(host, host, seed);
            double before = again.field().force(0).spirit();
            again.field().force(0).hearten(2);
            assertEquals(2 * before, again.field().force(0).spirit(), 1e-9);
            cheered += again.fight() == 0 ? 1 : 0;
        }
        assertTrue(worst < 0.7 && best > 1.4, "from " + worst + " to " + best);
        assertTrue(cheered >= plain + 6, cheered + " battles won with good words, " + plain + " without");
    }

    @Test
    void everybodyHasAPlaceAndAGroup() {
        Meadow m = meet("footman:1:12,archer:1:6,ostrane_lancer:3:4", "footman:1:20", 3);
        Force f = m.field().force(0);
        for (String name : List.of(Captain.FOOT, Captain.BOWS, Captain.HORSE)) {
            assertNotNull(f.group(name), name);
        }
        List<Soldier> all = new ArrayList<>();
        f.groups().forEach(g -> all.addAll(g.members()));
        assertEquals(22, all.size());
        assertEquals(Formation.WEDGE, f.group(Captain.HORSE).formation());
        assertEquals(Formation.LOOSE, f.group(Captain.BOWS).formation());
    }

    @Test
    void whoeverIsFrightenedEnoughRuns() {
        Meadow m = meet("footman:1:10", "footman:1:10", 9);
        Soldier s = m.field().force(0).soldiers().getFirst();
        assertTrue(s.steady() && s.nerve() > 40);
        s.shake(500);
        for (int i = 0; i < 60 && !s.broken(); i++) {
            m.tick();
        }
        assertTrue(s.broken() && s.up() && !s.steady(), "runs, but lives");
        Force f = m.field().force(0);
        for (double past : new double[] {-12, -2, 0, 5, 25}) {
            s.stand(f.edgeX() - f.faceX() * past, 0, f.edgeZ() - f.faceZ() * past, 0);
            Motion on = m.field().direct(s);
            assertTrue(-on.x() * f.faceX() - on.z() * f.faceZ() > 0.05, "keeps running " + past + " blocks past the edge of the field");
        }
    }

    @Test
    void manyWhoWantTheSameEnemyDoNotStandInEachOther() {
        int all = 0;
        int inside = 0;
        for (int fight = 0; fight < 6; fight++) {
            Meadow m = meet("ostrane_knight:3:2", "vaelmark_bondi:1:25", 40 + fight);
            for (int i = 0; i < 1200 && m.field().winner() < 0; i++) {
                m.tick();
                List<Soldier> many = m.field().force(1).soldiers().stream().filter(Soldier::steady).toList();
                for (Soldier s : many) {
                    all++;
                    inside += many.stream().anyMatch(o -> o != s && Math.hypot(o.x() - s.x(), o.z() - s.z()) < 0.45) ? 1 : 0;
                }
            }
        }
        assertTrue(inside < 0.02 * all, "in " + inside + " of " + all + " looks somebody stood in a friend");
    }

    @Test
    void ordersAreFollowed() {
        Meadow m = meet("footman:1:16", "footman:1:16", 11);
        Group g = m.field().force(0).group(Captain.FOOT);
        g.command(true);
        double x = m.field().force(0).edgeX();
        double z = m.field().middleZ() - m.field().force(0).faceZ() * 60;
        g.form(Formation.WALL);
        g.hold(x + 20, z, m.field().force(0).faceX(), m.field().force(0).faceZ());
        for (int i = 0; i < 260; i++) {
            m.tick();
        }
        assertEquals(Order.HOLD, g.order(), "no captain speaks over a player");
        assertEquals(Formation.WALL, g.formation());
        double off = 0;
        for (Soldier s : g.members()) {
            off = Math.max(off, Math.hypot(s.x() - g.placeX(s), s.z() - g.placeZ(s)));
        }
        assertTrue(off < 2.5, "somebody is " + off + " blocks from their place");
        g.charge();
        double before = m.field().force(1).group(Captain.FOOT).members().stream().mapToDouble(o -> Math.hypot(o.x() - g.x, o.z() - g.z)).min().orElseThrow();
        for (int i = 0; i < 200; i++) {
            m.tick();
        }
        double nearest = Double.MAX_VALUE;
        for (Soldier s : g.members()) {
            for (Soldier o : m.field().force(1).soldiers()) {
                nearest = Math.min(nearest, Math.hypot(s.x() - o.x(), s.z() - o.z()));
            }
        }
        assertTrue(nearest < before - 10, "a charge goes forward: " + before + " to " + nearest);
    }
}
