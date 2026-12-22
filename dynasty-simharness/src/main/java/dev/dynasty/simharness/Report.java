package dev.dynasty.simharness;

import dev.dynasty.content.GameContent;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.StateView;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** Text output. */
final class Report {
    private Report() {
    }

    static String csv(List<SimHarness.Result> results) {
        TreeSet<String> keys = new TreeSet<>();
        results.forEach(r -> keys.addAll(r.metrics().keySet()));
        StringBuilder b = new StringBuilder("seed,generate_ms,tick_us,violations");
        keys.forEach(k -> b.append(',').append(k));
        for (SimHarness.Result r : results) {
            b.append('\n').append(r.seed()).append(',').append(r.generateMillis()).append(',')
                    .append(String.format(Locale.ROOT, "%.2f", r.tickMicros())).append(',').append(r.violations().size());
            keys.forEach(k -> b.append(',').append(String.format(Locale.ROOT, "%.4f", r.metrics().getOrDefault(k, 0.0))));
        }
        return b.append('\n').toString();
    }

    static String summary(List<SimHarness.Result> results) {
        StringBuilder b = new StringBuilder();
        line(b, "generate_ms", results.stream().mapToDouble(SimHarness.Result::generateMillis).toArray());
        line(b, "tick_us", results.stream().mapToDouble(SimHarness.Result::tickMicros).toArray());
        for (String k : results.get(0).metrics().keySet()) {
            line(b, k, results.stream().mapToDouble(r -> r.metrics().get(k)).toArray());
        }
        int broken = 0;
        for (SimHarness.Result r : results) {
            broken += r.violations().isEmpty() ? 0 : 1;
            r.violations().stream().limit(5).forEach(v -> b.append("VIOLATION seed ").append(r.seed()).append(": ")
                    .append(v).append('\n'));
        }
        return b.append(results.size()).append(" seeds, ").append(broken).append(" with invariant violations").toString();
    }

    private static void line(StringBuilder b, String name, double[] v) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        double sum = 0;
        for (double x : v) {
            min = Math.min(min, x);
            max = Math.max(max, x);
            sum += x;
        }
        b.append(String.format(Locale.ROOT, "%-28s mean %10.2f   min %10.2f   max %10.2f%n", name, sum / v.length, min, max));
    }

    static String chronicle(StateView s, GameContent content) {
        StringBuilder b = new StringBuilder();
        for (ChronicleEntry e : s.chronicle()) {
            long year = Math.floorDiv(e.day(), (long) CampaignDate.DAYS_PER_YEAR);
            b.append(year < 0 ? -year + (year == -1 ? " year before" : " years before") : "Year " + (year + 1)).append(": ")
                    .append(e.describe(content)).append('\n');
        }
        return b.toString();
    }
}
