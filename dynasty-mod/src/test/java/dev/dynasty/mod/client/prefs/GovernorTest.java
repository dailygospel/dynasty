package dev.dynasty.mod.client.prefs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GovernorTest {
    private final Governor governor = new Governor();

    /** Half seconds with this many pictures a second. */
    private int run(double seconds, int rate) {
        int level = 0;
        for (double t = 0; t < seconds; t += 0.5) {
            level = governor.look(0.5, rate / 2, 60);
        }
        return level;
    }

    @Test
    void leavesASmoothGameAlone() {
        assertEquals(0, run(600, 60));
        assertEquals(0, run(600, 58), "a little under the target is no reason to do anything");
    }

    @Test
    void aStutterIsNoReasonToDoAnything() {
        for (int i = 0; i < 50; i++) {
            run(0.5, 20);
            assertEquals(0, run(5, 60));
        }
    }

    @Test
    void takesAwayStepByStepButNeverMoreThanThereIs() {
        assertEquals(1, run(2, 30));
        assertEquals(2, run(2, 30));
        assertEquals(Governor.MOST, run(60, 30));
    }

    @Test
    void givesEverythingBackOnceThereIsTime() {
        run(60, 30);
        assertEquals(0, run(120, 60));
    }

    /** A machine that is smooth at the first level and not without it should not be made to jump between the two for ever. */
    @Test
    void triesLessOftenWhatFailed() {
        int early = 0;
        int late = 0;
        int level = run(2, 40);
        for (int i = 0; i < 2 * 3600; i++) {
            int next = governor.look(0.5, level == 0 ? 20 : 30, 60);
            if (next < level) {
                if (i < 1200) {
                    early++;
                } else if (i >= 6000) {
                    late++;
                }
            }
            level = next;
        }
        assertTrue(early >= 2, "tried " + early + " times in the first ten minutes");
        assertTrue(late <= 2, "tried " + late + " times in the last ten minutes");
    }

    @Test
    void noTargetGivesEverythingBackAtOnce() {
        run(60, 30);
        assertEquals(0, governor.look(0.5, 10, 0));
    }
}
