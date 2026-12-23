package dev.dynasty.combat;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.brain.Steps;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * M3 acceptance, as far as a machine can judge it: a bandit falls to somebody who blocks and dodges, and beats somebody who
 * only hammers the attack button.
 */
class DuelTest {
    private static final int ROUNDS = 300;
    private static final Loadout SWORD = new Loadout(Duel.CONTENT.weapon("arming_sword"),
            Optional.of(Duel.CONTENT.shields().get("round_shield")), Duel.CONTENT.armour("cloth"));
    private static final Loadout GREAT = new Loadout(Duel.CONTENT.weapon("greatsword"), Optional.empty(), Duel.CONTENT.armour("cloth"));

    /** Runs at the enemy and clicks as fast as fingers allow. */
    private static Duel.Mind masher(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        int[] t = new int[1];
        return (self, foe, d) -> {
            t[0]++;
            if (t[0] % 3 == 0 && d < 3.5) {
                self.fighter.press(d > 1.9 ? Direction.FORWARD : r.nextBoolean() ? Direction.LEFT : Direction.NONE);
            } else if (t[0] % 3 == 1) {
                self.fighter.release();
            }
            return new Steps(d > 1.5 ? 1 : 0, 0, d > 4);
        };
    }

    /**
     * A player who has understood the fight but is no machine: a quarter of a second to react, one attack in six missed
     * altogether. Leaves a raised shield alone, blocks light attacks, dodges heavy ones, strikes back into the recovery, hard if the enemy reels, keeps breath in reserve.
     */
    private static Duel.Mind duellist(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        int[] seen = new int[1];
        boolean[] awake = {true};
        int[] guard = new int[1];
        int[] wait = new int[1];
        int[] hold = new int[1];
        return (self, foe, d) -> {
            Fighter me = self.fighter;
            Fighter it = foe.fighter;
            if (hold[0]-- <= 0) {
                me.release();
            }
            wait[0]--;
            boolean threat = it.isWindingUp() && d < 3.4;
            if (threat) {
                if (seen[0]++ == 0) {
                    awake[0] = r.nextInt(6) != 0;
                }
                if (awake[0] && seen[0] > 5 + r.nextInt(2)) {
                    if (it.move().heavy()) {
                        if (it.move().activeStart() - it.actTick() <= 2 && !it.isHolding() && me.act() != Act.DODGE) {
                            me.dodge(r.nextBoolean() ? Direction.LEFT : Direction.RIGHT);
                        }
                    } else {
                        guard[0] = 13;
                    }
                }
            } else {
                seen[0] = 0;
            }
            me.guard(guard[0]-- > 0);
            boolean open = it.act() == Act.REEL || it.act() == Act.STAGGER || it.act() == Act.STRIKE && it.actTick() >= it.move().activeEnd();
            if (d < 2 && !threat && me.act() != Act.STRIKE && me.stamina() > 35 && wait[0] <= 0 && (open || it.act() != Act.GUARD && r.nextInt(14) == 0)) {
                me.guard(false);
                me.press(r.nextBoolean() ? Direction.LEFT : Direction.NONE);
                wait[0] = open ? 6 : 16;
                // Somebody wide open has earned the heavy one.
                hold[0] = it.act() == Act.REEL && it.actTick() < 12 ? Fighter.HOLD + 3 : 0;
            }
            return me.stamina() < 30 ? new Steps(-1, 0.4, false) : new Steps(d > 1.7 ? 1 : d < 1.2 ? -0.5 : 0, 0.3, false);
        };
    }

    private interface Minds {
        Duel.Mind of(long seed);
    }

    private static double wins(String name, Loadout loadout, Minds mind, List<String> foes) {
        int won = 0;
        int draws = 0;
        double health = 0;
        long ticks = 0;
        for (int i = 0; i < ROUNDS; i++) {
            Duel duel = new Duel(loadout, mind.of(i), foes, i * 31L + 7);
            Boolean w = duel.fight();
            draws += w == null ? 1 : 0;
            if (Boolean.TRUE.equals(w)) {
                won++;
                health += duel.hero.health;
            }
            ticks += duel.ticks;
        }

        System.out.printf("%-34s won %5.1f%%  draws %d  health left %3.0f  %4.1f s%n", name + " v " + foes, 100.0 * won / ROUNDS, draws,
                health / Math.max(1, won), ticks / 20.0 / ROUNDS);
        return won / (double) ROUNDS;
    }

    @Test
    void banditsFallToSkillAndNotToHammering() {
        for (String foe : List.of("cutthroat", "brute")) {
            double skill = wins("duellist, sword and shield", SWORD, DuelTest::duellist, List.of(foe));
            double great = wins("duellist, greatsword", GREAT, DuelTest::duellist, List.of(foe));
            double mash = wins("masher, sword and shield", SWORD, DuelTest::masher, List.of(foe));
            double mashGreat = wins("masher, greatsword", GREAT, DuelTest::masher, List.of(foe));
            assertTrue(skill >= 0.75, foe + " beats a good player too often: " + skill);
            assertTrue(great >= 0.6, foe + " beats a good greatsword too often: " + great);
            assertTrue(mash <= 0.35 && mashGreat <= 0.4, foe + " falls to button mashing: " + mash + ", " + mashGreat);
        }
    }

    @Test
    void threeAtOnceAreHardButPossible() {
        double skill = wins("duellist, sword and shield", SWORD, DuelTest::duellist, List.of("cutthroat", "cutthroat", "brute"));
        double mash = wins("masher, sword and shield", SWORD, DuelTest::masher, List.of("cutthroat", "cutthroat", "brute"));
        assertTrue(skill >= 0.08 && skill <= 0.8, "three bandits: " + skill);
        assertTrue(mash <= 0.03, "three bandits fall to button mashing: " + mash);
    }

    /** The first people a new player fights, one after the other or, if they are careless, all at once. */
    @Test
    void grainThievesForgiveABeginner() {
        Loadout padded = new Loadout(SWORD.weapon(), SWORD.shield(), Duel.CONTENT.armour("padded"));
        double one = wins("masher, sword and shield", padded, DuelTest::masher, List.of("thief"));
        double three = wins("duellist, sword and shield", padded, DuelTest::duellist, List.of("thief", "thief", "thief"));
        double mash = wins("masher, sword and shield", padded, DuelTest::masher, List.of("thief", "thief", "thief"));
        assertTrue(one >= 0.5, "a single thief should fall even to a beginner: " + one);
        assertTrue(three >= 0.55, "three thieves are too much for somebody who listened to Hob: " + three);
        assertTrue(mash <= 0.4, "three thieves should not fall to somebody who did not: " + mash);
    }

    /** The guards of the vault are what the first chapters prepare for: not to be beaten in rags, however good one is. */
    @Test
    void theVaultAsksForBetterGear() {
        Loadout mail = new Loadout(SWORD.weapon(), SWORD.shield(), Duel.CONTENT.armour("mail"));
        for (String guard : List.of("warden", "prelate")) {
            double rags = wins("duellist, sword and cloth", SWORD, DuelTest::duellist, List.of(guard));
            assertTrue(rags <= 0.1, guard + " falls to somebody in rags: " + rags);
        }
        List<String> hall = List.of("drowned_sentinel", "drowned_sentinel");
        double rags = wins("duellist, sword and cloth", SWORD, DuelTest::duellist, hall);
        double steel = wins("duellist, sword and mail", mail, DuelTest::duellist, hall);
        assertTrue(rags <= 0.6, "two sentinels fall to somebody in rags: " + rags);
        assertTrue(steel >= 0.6 && steel > rags, "mail does not help enough against two sentinels: " + rags + ", " + steel);
    }
}
