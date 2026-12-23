package dev.dynasty.combat.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

/** Everybody has a place, and nobody has somebody else's. */
class FormationTest {
    @Property
    void everybodyHasRoom(@ForAll Formation f, @ForAll @IntRange(min = 1, max = 150) int count) {
        double[][] places = f.places(count, 1);
        assertEquals(count, places.length);
        for (int i = 0; i < count; i++) {
            for (int k = i + 1; k < count; k++) {
                double d = Math.hypot(places[i][0] - places[k][0], places[i][1] - places[k][1]);
                assertTrue(d > 0.85, f + " of " + count + ": " + i + " and " + k + " stand " + d + " apart");
            }
        }
    }

    @Property
    void theFrontRankComesFirstAndTheMiddleIsTheMiddle(@ForAll Formation f, @ForAll @IntRange(min = 1, max = 150) int count) {
        double[][] places = f.places(count, 1);
        double sum = 0;
        int front = 0;
        for (int i = 0; i < count; i++) {
            assertTrue(i == 0 || places[i][1] >= places[i - 1][1], "ranks go from front to back");
            if (places[i][1] == 0) {
                sum += places[i][0];
                front++;
            }
        }
        assertEquals(0, sum / front, 0.26, f + " of " + count + " stands beside its own middle");
    }

    @Test
    void aWallIsCloserThanALineAndALooseOrderWider() {
        assertTrue(Formation.WALL.width(40, 1) < Formation.LINE.width(40, 1));
        assertTrue(Formation.LINE.width(40, 1) < Formation.LOOSE.width(40, 1));
        assertEquals(1, places(Formation.WEDGE), "a wedge has one at its point");
    }

    private static int places(Formation f) {
        int front = 0;
        for (double[] p : f.places(21, 1)) {
            front += p[1] == 0 ? 1 : 0;
        }
        return front;
    }
}
