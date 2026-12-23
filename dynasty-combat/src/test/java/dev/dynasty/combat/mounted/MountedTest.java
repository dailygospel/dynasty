package dev.dynasty.combat.mounted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.Weapon;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A horse is fast, heavy and hard to turn, and all three matter to whoever stands in its way. */
class MountedTest {
    private static final CombatContent CONTENT = CombatContent.loadBundled();
    private static final Steed COURSER = CONTENT.steeds().get("courser");
    private static final Steed DESTRIER = CONTENT.steeds().get("destrier");

    private static List<Weapon> lances() {
        List<Weapon> all = CONTENT.weapons().values().stream().filter(Weapon::couched).toList();
        assertTrue(!all.isEmpty(), "there is a lance");
        return all;
    }

    @Test
    void aHorseTakesTimeToGatherSpeedAndToLoseIt() {
        for (Steed s : CONTENT.steeds().values()) {
            double v = 0;
            int ticks = 0;
            while (v < s.speed() * 0.98) {
                double next = Gallop.speed(s, v, 1);
                assertTrue(next > v && next <= s.speed(), s.id() + " gathers speed until it has all of it");
                v = next;
                ticks++;
                assertTrue(ticks < 400, s.id() + " never gets there");
            }
            assertTrue(ticks > 40, s.id() + " is at full speed after " + ticks + " ticks");
            int stop = 0;
            while (v > 0) {
                v = Gallop.speed(s, v, 0);
                stop++;
            }
            assertTrue(stop > 10 && stop < ticks, s.id() + " stops within " + stop + " ticks");
        }
    }

    @Test
    void theFasterTheWider() {
        double last = Double.MAX_VALUE;
        for (double v = 0; v <= 0.6; v += 0.02) {
            double turn = Gallop.turn(v);
            assertTrue(turn <= last && turn > 0, "at " + v);
            last = turn;
        }
        assertTrue(Gallop.turn(5, 340, 0.6) < 5, "it takes the short way round");
        assertEquals(90, Gallop.turn(89, 90, 0.3), 1e-9, "and does not go past");
    }

    @Test
    void aLanceAtAWalkIsAStickAndAtAGallopTheEndOfAnybody() {
        for (Weapon lance : lances()) {
            Blow walk = Impact.lance(lance, COURSER, Gallop.WALK, 0);
            Blow gallop = Impact.lance(lance, COURSER, COURSER.speed(), 0);
            Blow tilt = Impact.lance(lance, COURSER, 2 * COURSER.speed(), 0);
            assertTrue(gallop.damage().total() > 3 * walk.damage().total(), lance.id() + " does " + walk.damage().total() + " at a walk and " + gallop.damage().total() + " at a gallop");
            assertTrue(tilt.damage().total() > gallop.damage().total(), "riding at each other is worse");
            assertTrue(Impact.lance(lance, DESTRIER, 0.45, 0).damage().total() > Impact.lance(lance, COURSER, 0.45, 0).damage().total(), "a heavier horse is behind it");
            assertTrue(gallop.heavy());
        }
    }

    @Test
    void backingAwayFromALanceIsNoUse() {
        Blow none = Impact.lance(lances().getFirst(), COURSER, -0.3, 0);
        assertEquals(Impact.lance(lances().getFirst(), COURSER, 0, 0).damage().total(), none.damage().total(), 1e-9);
    }

    @Test
    void shieldsShoulderToShoulderStopAHorse() {
        for (Steed s : CONTENT.steeds().values()) {
            assertTrue(Impact.kept(s, true) < 0.5 * Impact.kept(s, false), s.id());
            assertTrue(Impact.kept(s, false) < 1, s.id() + " goes through people as if they were air");
        }
        assertTrue(Impact.trample(DESTRIER, 0.47, 0).damage().total() > Impact.trample(COURSER, 0.47, 0).damage().total());
        assertTrue(Impact.trample(COURSER, Gallop.WALK, 0).damage().total() < 2, "a walking horse pushes, no more");
    }

    @Test
    void aBladeFromTheSaddleBitesDeeper() {
        Blow foot = Impact.trample(COURSER, 0.3, 0);
        Blow ridden = Impact.carried(foot, 0.5);
        assertEquals(1.6, ridden.damage().total() / foot.damage().total(), 1e-6);
        assertEquals(foot.damage().total(), Impact.carried(foot, -1).damage().total(), 1e-6);
    }
}
