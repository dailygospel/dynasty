package dev.dynasty.strategy.holding;

import java.util.function.ToDoubleFunction;

/**
 * Something that has to be the case, written like {@code loyalty < 30}, {@code building:smithy} or {@code !policy:festivals}.
 *
 * @param subject what is looked at
 * @param op how it compares: {@code <}, {@code >=} or {@code =}
 * @param value what it is compared with
 */
public record Demand(String subject, String op, double value) {
    /**
     * @param text as written above
     * @return the demand
     */
    public static Demand parse(String text) {
        String[] w = text.trim().split("\\s+");
        if (w.length == 1) {
            return w[0].startsWith("!") ? new Demand(w[0].substring(1), "<", 1) : new Demand(w[0], ">=", 1);
        }
        if (w.length != 3 || !w[1].matches("<|>=|=")) {
            throw new IllegalArgumentException("Cannot read condition: " + text);
        }
        return new Demand(w[0], w[1], Double.parseDouble(w[2]));
    }

    /**
     * @param values looks up a subject
     * @return whether it is the case
     */
    public boolean met(ToDoubleFunction<String> values) {
        double v = values.applyAsDouble(subject);
        return switch (op) {
            case "<" -> v < value;
            case ">=" -> v >= value;
            default -> v == value;
        };
    }
}
