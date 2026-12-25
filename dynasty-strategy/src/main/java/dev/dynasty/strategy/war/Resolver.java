package dev.dynasty.strategy.war;

import dev.dynasty.content.TroopKind;
import dev.dynasty.core.id.DynastyId;
import java.util.EnumMap;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Decides battles nobody plays in, in rounds after Lanchester: each side wears the other down in proportion to what it
 * still has, until one of them has lost too many to stay. The {@link Strengths} it reckons with are measured, not guessed:
 * they come from whole battles fought soldier by soldier.
 */
public final class Resolver {
    /** Share of a host after whose loss it breaks. */
    private static final double BREAKING = 0.4;
    /** Share of the fallen who are dead; the rest are carried off and mend. */
    private static final double DEADLY = 0.5;
    private static final double PACE = 0.055;

    private final Strengths strengths;

    /** @param strengths what everybody is worth */
    public Resolver(Strengths strengths) {
        this.strengths = strengths;
    }

    /**
     * One side.
     *
     * @param troops soldiers
     * @param culture where they come from
     * @param skill how well they are led, 0 to 20
     */
    public record Side(Roster troops, DynastyId culture, int skill) {
    }

    /**
     * How a battle went.
     *
     * @param firstWon who won
     * @param rounds how long it took
     * @param firstFallen fallen of the first side, the wounded included
     * @param secondFallen fallen of the second side, the wounded included
     */
    public record Result(boolean firstWon, int rounds, Roster firstFallen, Roster secondFallen) {
        /** @return those of the first side who will not come home */
        public Roster firstDead() {
            return firstFallen.part((int) Math.round(firstFallen.size() * DEADLY));
        }

        /** @return those of the second side who will not come home */
        public Roster secondDead() {
            return secondFallen.part((int) Math.round(secondFallen.size() * DEADLY));
        }
    }

    /**
     * @param a one side
     * @param b the other
     * @return the logarithm of the odds on the first side
     */
    public double edge(Side a, Side b) {
        return strengths.edge(a, b);
    }

    /**
     * @param a one side
     * @param b the other
     * @return how likely the first side is to win, 0 to 1
     */
    public double odds(Side a, Side b) {
        return odds(a, b, 1);
    }

    /**
     * @param a who storms
     * @param b who stands on the walls
     * @param walls how many times what they are the walls make of them
     * @return how likely the first side is to win, 0 to 1
     */
    public double odds(Side a, Side b, double walls) {
        double x = strengths.edge(a, b, walls);
        return 1 / (1 + StrictMath.exp(-x));
    }

    /**
     * Fights it out.
     *
     * @param a one side
     * @param b the other
     * @param rng dice
     * @return how it went
     */
    public Result fight(Side a, Side b, SplittableRandom rng) {
        return fight(a, b, 1, rng);
    }

    /**
     * Fights it out where one side has something to stand behind.
     *
     * @param a who storms
     * @param b who stands on the walls
     * @param walls how many times what they are the walls make of them
     * @param rng dice
     * @return how it went
     */
    public Result fight(Side a, Side b, double walls, SplittableRandom rng) {
        if (a.troops().size() == 0 || b.troops().size() == 0) {
            return new Result(a.troops().size() > 0, 0, Roster.NONE, Roster.NONE);
        }
        // The day's luck is thrown once, before the first blow: who has the sun in their eyes, whose left holds.
        double u = Math.clamp(rng.nextDouble(), 1e-6, 1 - 1e-6);
        double edge = strengths.edge(a, b, walls) - StrictMath.log(u / (1 - u));
        boolean first = edge > 0;
        // In the end the stronger side loses little if it was much stronger, and nearly as much as the other if it was not.
        double power = StrictMath.exp(Math.clamp(Math.abs(edge), 0, 9) * 0.16);
        double mine = 1;
        double theirs = 1;
        int rounds = 0;
        while (theirs > 1 - BREAKING) {
            double hitting = PACE * (0.85 + 0.3 * rng.nextDouble());
            double answered = PACE / power * (0.85 + 0.3 * rng.nextDouble());
            theirs -= hitting * mine;
            mine -= answered * theirs;
            rounds++;
        }
        double pursued = 0.05 + 0.13 * rng.nextDouble();
        Roster won = fallen(first ? a : b, 1 - mine);
        Roster lost = fallen(first ? b : a, Math.min(0.95, 1 - theirs + pursued));
        return new Result(first, rounds, first ? won : lost, first ? lost : won);
    }

    /** Those with the least armour fall first. */
    private static Roster fallen(Side s, double share) {
        Map<TroopKind, Double> w = new EnumMap<>(TroopKind.class);
        s.troops().men().forEach((k, n) -> w.put(k, n * (k.rides() ? 0.6 : 1.4 - 0.2 * k.tier())));
        int n = (int) Math.round(s.troops().size() * Math.clamp(share, 0, 1));
        Roster r = Roster.share(w, n);
        // Never more of a kind than there were.
        r = r.minus(r.minus(s.troops()));
        return r.size() == n ? r : r.plus(s.troops().minus(r).part(n - r.size()));
    }
}
