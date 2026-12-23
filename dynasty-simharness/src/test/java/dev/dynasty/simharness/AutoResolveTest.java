package dev.dynasty.simharness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.war.Resolver;
import dev.dynasty.strategy.war.Strengths;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * The M6 acceptance: a battle nobody watches ends the way it would have ended in front of everybody. {@code fought.txt}
 * holds fifty battles the strengths were not fitted to, each fought hundreds of times soldier by soldier.
 */
class AutoResolveTest {
    /** How far a reckoning may be from what was fought. */
    private static final double NEAR = 0.10;

    private final Resolver resolver = new Resolver(Strengths.loadBundled());

    private static List<BattleHarness.Fought> fought() throws IOException {
        try (InputStream in = AutoResolveTest.class.getResourceAsStream("/fought.txt")) {
            return BattleHarness.read(new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        }
    }

    /**
     * On average the resolver is within a few points of what was fought. A handful of battles in fifty turn on something
     * it does not know, such as how one people's archers fare against another's riders, and those may be further off.
     */
    @Test
    void fiftyBattlesEndAsTheResolverSays() throws IOException {
        List<BattleHarness.Fought> all = fought();
        assertEquals(50, all.size());
        double[] off = BattleHarness.apart(resolver, all);
        double average = Arrays.stream(off).average().orElseThrow();
        long near = Arrays.stream(off).filter(d -> d <= NEAR).count();
        assertTrue(average <= NEAR / 2, "The resolver is " + average * 100 + " points off on average");
        assertTrue(near >= 43, "Only " + near + " of 50 battles are within ten points");
        double fought = all.stream().mapToDouble(f -> f.outcome().won()).average().orElseThrow();
        double reckoned = all.stream().mapToDouble(f -> resolver.odds(f.a(), f.b())).average().orElseThrow();
        assertEquals(fought, reckoned, 0.03, "over all fifty");
    }

    /** The victors' losses and those of the beaten are what they are on the field. */
    @Test
    void asManyFallAsOnTheField() throws IOException {
        SplittableRandom dice = new SplittableRandom(5);
        double[] fell = new double[2];
        double[] reckoned = new double[2];
        // Where it is clear who wins, the first side's losses are the losses of the winner or of the loser.
        List<BattleHarness.Fought> clear = fought().stream().filter(f -> f.outcome().won() < 0.1 || f.outcome().won() > 0.9).toList();
        for (BattleHarness.Fought f : clear) {
            int first = f.outcome().won() > 0.5 ? 0 : 1;
            fell[first] += f.outcome().lost() / clear.size();
            fell[1 - first] += f.outcome().slew() / clear.size();
            for (int i = 0; i < 100; i++) {
                Resolver.Result r = resolver.fight(f.a(), f.b(), dice);
                reckoned[first] += r.firstFallen().size() / (double) f.a().troops().size() / clear.size() / 100;
                reckoned[1 - first] += r.secondFallen().size() / (double) f.b().troops().size() / clear.size() / 100;
            }
        }
        assertEquals(fell[0], reckoned[0], 0.06, "of the winners");
        assertEquals(fell[1], reckoned[1], 0.06, "of the losers");
    }

    /** Fails when a weapon, a troop or a rule of battle has changed so much that everything has to be fought and fitted again. */
    @Test
    void battlesStillGoTheWayTheyDid() throws IOException {
        BattleHarness harness = new BattleHarness();
        // Those that could go either way say the most about whether anything changed.
        List<BattleHarness.Fought> close = fought().stream().filter(f -> f.outcome().won() > 0.2 && f.outcome().won() < 0.8).limit(12).toList();
        int each = 16;
        double[] now = IntStream.range(0, close.size()).mapToDouble(i -> harness.fight(close.get(i).a(), close.get(i).b(), each, 77 + i).won()).toArray();
        double[] then = close.stream().mapToDouble(f -> f.outcome().won()).toArray();
        double surprise = IntStream.range(0, now.length).mapToDouble(i -> Math.pow(now[i] - then[i], 2) / (then[i] * (1 - then[i]) / each)).sum() / now.length;
        // One is what chance alone makes of it; the same dice are thrown every time, so a pass stays a pass.
        assertTrue(surprise < 2.2, () -> "Battles go differently now: " + Arrays.toString(now) + " instead of " + Arrays.toString(then)
                + ". Sample, fit and compare again as docs/SYSTEMS.md says.");
    }
}
