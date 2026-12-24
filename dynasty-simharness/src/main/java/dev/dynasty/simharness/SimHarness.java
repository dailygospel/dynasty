package dev.dynasty.simharness;

import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Difficulty;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.LongStream;

/**
 * Command line front end.
 *
 * <pre>
 * ./gradlew :dynasty-simharness:run --args="--seeds 1-10 --years 100 --out build/harness"
 * </pre>
 */
public final class SimHarness {
    private static final String USAGE = """
            Options:
              --seeds A-B      seed range, inclusive (default 1-1)
              --years N        years to simulate after generation (default 0)
              --size N         continent size in blocks (default 12288)
              --kingdoms N     founding kingdoms (default 6)
              --history N      years of history before the campaign (default 100)
              --out DIR        output folder (default build/harness)
              --no-map         skip map images
            """;

    private SimHarness() {
    }

    /**
     * Result of one seed.
     *
     * @param seed seed
     * @param generateMillis time to create the world, history included
     * @param tickMicros mean time per strategic tick
     * @param violations broken invariants, empty if sound
     * @param metrics balance metrics
     */
    public record Result(long seed, long generateMillis, double tickMicros, List<String> violations,
                         Map<String, Double> metrics) {
    }

    /**
     * Entry point.
     *
     * @param args see usage
     * @throws IOException if output cannot be written
     */
    public static void main(String[] args) throws IOException {
        Map<String, String> o = options(args);
        String[] range = o.get("seeds").split("-(?=\\d)");
        long from = Long.parseLong(range[0]);
        long to = Long.parseLong(range[range.length - 1]);
        int years = Integer.parseInt(o.get("years"));
        Path out = Path.of(o.get("out"));
        boolean maps = !o.containsKey("no-map");
        Files.createDirectories(out);
        GameContent content = GameContent.loadBundled();
        List<Result> results = LongStream.rangeClosed(from, to).parallel().mapToObj(seed -> {
            CampaignSettings s = new CampaignSettings(seed, Integer.parseInt(o.get("size")),
                    Integer.parseInt(o.get("kingdoms")), Integer.parseInt(o.get("history")), Difficulty.STANDARD);
            return run(s, content, years, maps ? out : null);
        }).toList();
        Files.writeString(out.resolve("stats.csv"), Report.csv(results));
        System.out.println(Report.summary(results));
        System.out.println("Output: " + out.toAbsolutePath());
        if (results.stream().anyMatch(r -> !r.violations().isEmpty())) {
            System.exit(1);
        }
    }

    /**
     * Generates and runs one world.
     *
     * @param settings settings
     * @param content content
     * @param years years to simulate
     * @param out folder for map and chronicle, or null for none
     * @return measurements
     */
    public static Result run(CampaignSettings settings, GameContent content, int years, Path out) {
        long t0 = System.nanoTime();
        Simulation sim = Simulation.create(settings, content, new SimpleEventBus());
        long t1 = System.nanoTime();
        List<String> violations = new ArrayList<>(Invariants.violations(sim.state()));
        if (out != null) {
            write(sim, content, out);
        }
        long busy = 0;
        // Every 13 days: often enough to catch a transient fault, and coprime with weeks and seasons.
        long step = 13L * CampaignDate.HOURS_PER_DAY;
        long total = years * CampaignDate.TICKS_PER_YEAR;
        Metrics metrics = new Metrics(content);
        for (long done = 0; done < total; done += step) {
            long a = System.nanoTime();
            sim.advance(Math.min(step, total - done));
            busy += System.nanoTime() - a;
            metrics.sample(sim.state());
            if (violations.size() < 20) {
                for (String v : Invariants.violations(sim.state())) {
                    violations.add("day " + sim.state().day() + ": " + v);
                }
            }
        }
        if (years == 0) {
            metrics.sample(sim.state());
        }
        return new Result(settings.seed(), (t1 - t0) / 1_000_000, total == 0 ? 0 : busy / 1e3 / total, violations,
                metrics.finish(sim));
    }

    private static void write(Simulation sim, GameContent content, Path out) {
        String name = "seed-" + sim.map().settings().seed();
        try {
            MapRenderer.write(MapRenderer.render(sim.map(), sim.state(), content), out.resolve(name + ".png"));
            Files.writeString(out.resolve(name + "-chronicle.txt"), Report.chronicle(sim.state(), content));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> o = new TreeMap<>(Map.of("seeds", "1-1", "years", "0", "size", Integer.toString(CampaignSettings.DEFAULT_SIZE), "kingdoms", "6",
                "history", "100", "out", "build/harness"));
        for (int i = 0; i < args.length; i++) {
            String key = args[i].startsWith("--") ? args[i].substring(2) : "";
            if (key.equals("no-map")) {
                o.put(key, "");
            } else if (o.containsKey(key) && i + 1 < args.length) {
                o.put(key, args[++i]);
            } else {
                System.err.println("Unknown option: " + args[i] + "\n" + USAGE);
                System.exit(2);
            }
        }
        return o;
    }
}
