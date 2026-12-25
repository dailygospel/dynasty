package dev.dynasty.simharness;

import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.battle.Meadow;
import dev.dynasty.combat.battle.Recruit;
import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.TroopKind;
import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.rpg.RpgContent;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Resolver;
import dev.dynasty.strategy.war.Roster;
import dev.dynasty.strategy.war.Strengths;
import dev.dynasty.strategy.war.Warfare;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/**
 * Fights battles soldier by soldier, and asks the {@link Resolver} what it would have said.
 *
 * <pre>
 * ./gradlew :dynasty-simharness:battles --args="fight ostrane:footman=40,bowman=10 grael:levy=60 100"
 * ... --args="storm castle whole ostrane:footman=60,levy=40 ostrane:footman=40,bowman=20 50"
 * ... --args="sample 400 40 1 fought.txt"          400 battles, each fought 40 times
 * ... --args="fit fought.txt strengths.json"       what everybody must be worth for the resolver to agree
 * ... --args="wars 50 200 7 real.txt"              50 battles that crowns gave each other in worlds from seed 7 on, each fought 200 times
 * ... --args="compare real.txt"                    whether the resolver agrees
 * </pre>
 */
public final class BattleHarness {
    /** How soon a captain attacks when nobody says otherwise. */
    public static final double BOLDNESS = 0.5;
    /** Battles taken from one world, and how long it may take to have them. */
    private static final int EACH = 2;
    private static final int YEARS = 12;
    /** Worlds that are simulated side by side. */
    private static final int WORLDS = 8;
    /** Throws of the dice it takes to know how many fall. */
    private static final int OFTEN = 500;
    /** The smallest and the largest host that is made up. */
    private static final int LEAST = 30;
    private static final int MOST = 300;

    private final CombatContent combat = CombatContent.loadBundled();
    private final RpgContent rpg = RpgContent.loadBundled();
    private final GameContent content = GameContent.loadBundled();

    /**
     * What came of fighting the same battle again and again.
     *
     * @param fights how often
     * @param won share that the first side won
     * @param lost share of the first side that fell
     * @param slew share of the second side that fell
     * @param seconds how long a battle took
     */
    public record Outcome(int fights, double won, double lost, double slew, double seconds) {
    }

    /**
     * @param side soldiers of a people
     * @return who they are on the field
     */
    public List<Recruit> people(Resolver.Side side) {
        List<Recruit> out = new ArrayList<>();
        side.troops().men().forEach((kind, n) -> {
            Troop t = troop(side.culture(), kind);
            for (int i = 0; i < n; i++) {
                out.add(new Recruit(t.role(), t.tier()));
            }
        });
        return out;
    }

    private Troop troop(DynastyId culture, TroopKind kind) {
        return rpg.troops().values().stream().filter(t -> t.kind() == kind && t.culture().equals(culture.toString())).findFirst().orElseThrow();
    }

    /**
     * Fights the same battle many times, on every core there is.
     *
     * @param a the first side
     * @param b the second side
     * @param fights how often
     * @param seed the same number gives the same battles
     * @return what came of it
     */
    public Outcome fight(Resolver.Side a, Resolver.Side b, int fights, long seed) {
        List<Recruit> one = people(a);
        List<Recruit> two = people(b);
        double[] sum = IntStream.range(0, fights).parallel().mapToObj(i -> {
            // Every other time the sides change places, so that the ground favours nobody.
            boolean swapped = i % 2 == 1;
            Meadow m = new Meadow(combat, swapped ? two : one, swapped ? one : two, swapped ? new int[] {b.skill(), a.skill()} : new int[] {a.skill(), b.skill()},
                    new double[] {BOLDNESS, BOLDNESS}, seed * 1_000_003 + i);
            int w = m.fight();
            double won = w < 0 ? 0.5 : (w == 0) != swapped ? 1 : 0;
            return new double[] {won, m.fallen(swapped ? 1 : 0), m.fallen(swapped ? 0 : 1), m.ticks() / 20.0};
        }).reduce(new double[4], (x, y) -> new double[] {x[0] + y[0], x[1] + y[1], x[2] + y[2], x[3] + y[3]});
        return new Outcome(fights, sum[0] / fights, sum[1] / fights / one.size(), sum[2] / fights / two.size(), sum[3] / fights);
    }

    /**
     * Storms the same walls many times, on every core there is.
     *
     * @param a who storms
     * @param b who is inside
     * @param walls what they are like
     * @param fights how often
     * @param seed the same number gives the same battles
     * @return what came of it
     */
    public Outcome storm(Resolver.Side a, Resolver.Side b, Meadow.Walls walls, int fights, long seed) {
        List<Recruit> one = people(a);
        List<Recruit> two = people(b);
        double[] sum = IntStream.range(0, fights).parallel().mapToObj(i -> {
            Meadow m = new Meadow(combat, one, two, new int[] {a.skill(), b.skill()}, new double[] {BOLDNESS, BOLDNESS}, seed * 1_000_003 + i, walls);
            int w = m.fight();
            return new double[] {w == 0 ? 1 : 0, m.fallen(0), m.fallen(1), m.ticks() / 20.0};
        }).reduce(new double[4], (x, y) -> new double[] {x[0] + y[0], x[1] + y[1], x[2] + y[2], x[3] + y[3]});
        return new Outcome(fights, sum[0] / fights, sum[1] / fights / one.size(), sum[2] / fights / two.size(), sum[3] / fights);
    }

    /**
     * Reads a side as one writes it on a command line: {@code ostrane:footman=40,bowman=10@8}.
     *
     * @param text a people, its soldiers, and how well they are led
     * @return the side
     */
    public static Resolver.Side side(String text) {
        String[] at = text.split("@");
        String[] p = at[0].split(":");
        Map<TroopKind, Integer> men = new EnumMap<>(TroopKind.class);
        for (String part : p[1].split(",")) {
            String[] kv = part.split("=");
            men.put(TroopKind.valueOf(kv[0].toUpperCase(Locale.ROOT)), Integer.parseInt(kv[1]));
        }
        return new Resolver.Side(new Roster(men), DynastyId.parse("dynasty:" + p[0]), at.length > 1 ? Integer.parseInt(at[1]) : 8);
    }

    /**
     * A battle and how it goes.
     *
     * @param a the first side
     * @param b the second side
     * @param outcome what came of fighting it
     */
    public record Fought(Resolver.Side a, Resolver.Side b, Outcome outcome) {
    }

    /**
     * Two hosts such as crowns might send, of peoples, sizes and arms drawn at random, neither of them without a chance.
     *
     * @param guess says about how strong they are
     * @param rng dice
     * @return the two
     */
    Resolver.Side[] match(Resolver guess, SplittableRandom rng) {
        List<Culture> cultures = content.cultures();
        Culture ours = cultures.get(rng.nextInt(cultures.size()));
        Culture theirs = cultures.get(rng.nextInt(cultures.size()));
        Resolver.Side a = new Resolver.Side(Roster.share(arms(ours, rng), (int) (LEAST * Math.pow(MOST / (double) LEAST, rng.nextDouble()))), ours.id(), rng.nextInt(21));
        Map<TroopKind, Double> arms = arms(theirs, rng);
        int skill = rng.nextInt(21);
        double wanted = rng.nextDouble() * 5 - 2.5;
        Resolver.Side best = null;
        double least = Double.MAX_VALUE;
        for (int n = LEAST * 3 / 4; n <= MOST * 4 / 3; n += Math.max(1, n / 40)) {
            Resolver.Side b = new Resolver.Side(Roster.share(arms, n), theirs.id(), skill);
            double off = Math.abs(guess.edge(a, b) - wanted);
            if (off < least) {
                least = off;
                best = b;
            }
        }
        return new Resolver.Side[] {a, best};
    }

    /** What a crown calls up, more or less: now and then it has no riders, or hardly anybody but archers. */
    private static Map<TroopKind, Double> arms(Culture c, SplittableRandom rng) {
        Map<TroopKind, Double> out = new EnumMap<>(TroopKind.class);
        c.muster().forEach((k, w) -> out.put(k, rng.nextInt(12) == 0 ? 0 : w * Math.exp(rng.nextGaussian() * 0.45)));
        if (out.values().stream().mapToDouble(d -> d).sum() < 0.05) {
            out.put(TroopKind.FOOTMAN, 1.0);
        }
        return out;
    }

    /** Hosts as they met in campaigns nobody played, a few from each world. */
    List<Resolver.Side[]> wars(int count, long seed) {
        List<Resolver.Side[]> out = new ArrayList<>();
        for (long s = seed; out.size() < count; s += WORLDS) {
            LongStream.range(s, s + WORLDS).parallel().mapToObj(this::met).toList().forEach(out::addAll);
        }
        return out.subList(0, count);
    }

    private List<Resolver.Side[]> met(long seed) {
        List<Resolver.Side[]> out = new ArrayList<>();
        Simulation sim = Simulation.create(CampaignSettings.standard(seed), content, new SimpleEventBus());
        Set<Integer> seen = new HashSet<>();
        for (int h = 0; h < YEARS * CampaignDate.TICKS_PER_YEAR && out.size() < EACH; h++) {
            sim.advance(1);
            for (Battle b : sim.state().battles().values()) {
                if (seen.add(b.id()) && out.size() < EACH) {
                    out.add(new Resolver.Side[] {Warfare.side(sim.state(), sim.state().hosts().get(b.attacker())), Warfare.side(sim.state(), sim.state().hosts().get(b.defender()))});
                }
            }
        }
        return out;
    }

    /** Fights so many battles so often and writes down how they went. */
    List<Fought> sample(Resolver guess, int count, int fights, long seed) {
        SplittableRandom rng = new SplittableRandom(seed);
        List<Resolver.Side[]> all = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            all.add(match(guess, rng));
        }
        return fight(all, fights, seed);
    }

    private List<Fought> fight(List<Resolver.Side[]> all, int fights, long seed) {
        List<Fought> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            out.add(new Fought(all.get(i)[0], all.get(i)[1], fight(all.get(i)[0], all.get(i)[1], fights, seed * 7919 + i)));
        }
        return out;
    }

    /**
     * @param s one side
     * @return the side as {@link #side} reads it
     */
    public static String text(Resolver.Side s) {
        return s.culture().path() + ":" + s.troops().men().entrySet().stream().map(e -> e.getKey().key() + "=" + e.getValue()).collect(Collectors.joining(","))
                + "@" + s.skill();
    }

    /**
     * @param battles battles that were fought
     * @return one line for each
     */
    public static List<String> write(List<Fought> battles) {
        return battles.stream().map(f -> String.format(Locale.ROOT, "%s %s %d %.4f %.4f %.4f %.0f", text(f.a()), text(f.b()), f.outcome().fights(), f.outcome().won(), f.outcome().lost(),
                f.outcome().slew(), f.outcome().seconds())).toList();
    }

    /**
     * @param lines what {@link #write} wrote
     * @return the battles
     */
    public static List<Fought> read(List<String> lines) {
        return lines.stream().filter(l -> !l.isBlank() && !l.startsWith("#")).map(l -> {
            String[] p = l.split(" ");
            return new Fought(side(p[0]), side(p[1]), new Outcome(Integer.parseInt(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4]), Double.parseDouble(p[5]),
                    Double.parseDouble(p[6])));
        }).toList();
    }

    /**
     * How far the resolver is from the battles that were fought.
     *
     * @param r resolver
     * @param battles battles
     * @return difference in the odds, from 0 to 1, by battle
     */
    public static double[] apart(Resolver r, List<Fought> battles) {
        return battles.stream().mapToDouble(f -> Math.abs(r.odds(f.a(), f.b()) - f.outcome().won())).toArray();
    }

    /** Share of each side that falls when the resolver decides the same battle many times over. */
    private static double[] fallen(Resolver r, Resolver.Side a, Resolver.Side b) {
        SplittableRandom dice = new SplittableRandom(1);
        double[] out = new double[2];
        for (int k = 0; k < OFTEN; k++) {
            Resolver.Result x = r.fight(a, b, dice);
            out[0] += x.firstFallen().size() / (double) OFTEN / a.troops().size();
            out[1] += x.secondFallen().size() / (double) OFTEN / b.troops().size();
        }
        return out;
    }

    private static void compare(Resolver r, List<Fought> battles) {
        double[] off = apart(r, battles);
        for (int i = 0; i < off.length; i++) {
            Fought f = battles.get(i);
            System.out.printf(Locale.ROOT, "%3.0f %% fought, %3.0f %% reckoned  %s v %s%n", f.outcome().won() * 100, r.odds(f.a(), f.b()) * 100, text(f.a()), text(f.b()));
        }
        double fought = battles.stream().mapToDouble(f -> f.outcome().won()).average().orElse(0);
        double reckoned = battles.stream().mapToDouble(f -> r.odds(f.a(), f.b())).average().orElse(0);
        System.out.printf(Locale.ROOT, "%d battles: %.1f points apart on average, %.1f at most, %d of them within 10; the first side wins %.1f %% of the fights and %.1f %% of the reckonings%n",
                off.length, Arrays.stream(off).average().orElse(0) * 100, Arrays.stream(off).max().orElse(0) * 100, Arrays.stream(off).filter(d -> d <= 0.1).count(), fought * 100, reckoned * 100);
        // Of the sides that nearly always win and of those that nearly always lose.
        double[] said = new double[2];
        double[] fell = new double[2];
        int clear = 0;
        for (Fought f : battles) {
            double won = f.outcome().won();
            if (won < 0.1 || won > 0.9) {
                double[] x = fallen(r, f.a(), f.b());
                int first = won > 0.5 ? 0 : 1;
                said[0] += x[first];
                said[1] += x[1 - first];
                fell[0] += first == 0 ? f.outcome().lost() : f.outcome().slew();
                fell[1] += first == 0 ? f.outcome().slew() : f.outcome().lost();
                clear++;
            }
        }
        System.out.printf(Locale.ROOT, "%d of them are clear: %.0f %% of the winners and %.0f %% of the losers fall in the fights, %.0f %% and %.0f %% in the reckonings%n", clear, fell[0] / clear * 100,
                fell[1] / clear * 100, said[0] / clear * 100, said[1] / clear * 100);
    }

    /**
     * Entry point.
     *
     * @param args what to do, see the class
     * @throws IOException if a file cannot be read or written
     */
    public static void main(String[] args) throws IOException {
        BattleHarness h = new BattleHarness();
        Resolver r = new Resolver(Strengths.loadBundled());
        switch (args[0]) {
            case "fight" -> {
                int n = Integer.parseInt(args[args.length - 1]);
                for (int i = 1; i + 1 < args.length - 1; i += 2) {
                    Resolver.Side a = side(args[i]);
                    Resolver.Side b = side(args[i + 1]);
                    long t = System.nanoTime();
                    Outcome o = h.fight(a, b, n, 1);
                    System.out.printf(Locale.ROOT, "%s v %s: first wins %.0f %% (resolver %.0f %%), falls %.0f %% against %.0f %%, %.0f s; %.0f ms each%n", args[i], args[i + 1],
                            o.won() * 100, r.odds(a, b) * 100, o.lost() * 100, o.slew() * 100, o.seconds(), (System.nanoTime() - t) / 1e6 / n);
                    // What it would do with the same battle, blow by blow.
                    double[] fall = fallen(r, a, b);
                    System.out.printf(Locale.ROOT, "    the resolver says %.0f %% against %.0f %% fall%n", fall[0] * 100, fall[1] * 100);
                }
            }
            case "storm" -> {
                Resolver.Side a = side(args[3]);
                Resolver.Side b = side(args[4]);
                int host = a.troops().size();
                boolean breach = args[2].equals("breached");
                Outcome o = h.storm(a, b, args[1].equals("town") ? Meadow.Walls.town(host, breach) : Meadow.Walls.castle(host, breach), Integer.parseInt(args[5]), 1);
                System.out.printf(Locale.ROOT, "%s, %s: %s storm %s and win %.0f %%, falls %.0f %% against %.0f %%, %.0f s; edge in the field %.2f%n", args[1], args[2], args[3], args[4],
                        o.won() * 100, o.lost() * 100, o.slew() * 100, o.seconds(), r.edge(a, b));
            }
            case "sample" -> Files.write(Path.of(args[4]), write(h.sample(r, Integer.parseInt(args[1]), Integer.parseInt(args[2]), Long.parseLong(args[3]))));
            case "wars" -> Files.write(Path.of(args[4]), write(h.fight(h.wars(Integer.parseInt(args[1]), Long.parseLong(args[3])), Integer.parseInt(args[2]), Long.parseLong(args[3]))));
            case "fit" -> Files.writeString(Path.of(args[2]), new Fitting(read(Files.readAllLines(Path.of(args[1])))).solve());
            case "compare" -> compare(r, read(Files.readAllLines(Path.of(args[1]))));
            default -> throw new IllegalArgumentException("Nobody knows how to " + args[0]);
        }
    }
}
