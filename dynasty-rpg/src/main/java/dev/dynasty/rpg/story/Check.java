package dev.dynasty.rpg.story;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A condition written as text: {@code flag:met}, {@code !flag:met}, {@code quest:bell = 2}, {@code coin >= 500}.
 *
 * @param subject what is asked about
 * @param negated whether the answer is turned around
 * @param test comparison; {@code !=} against 0 if none was written
 * @param value what it is compared with
 */
public record Check(String subject, boolean negated, String test, double value) {
    private static final Pattern FORM = Pattern.compile("(!)?([a-z_]+(?::[a-z0-9_/]+)?)(?:\\s*(>=|<=|=|<|>)\\s*(-?\\d+))?");

    /**
     * @param text condition
     * @return the check
     * @throws IllegalArgumentException if it makes no sense
     */
    public static Check parse(String text) {
        Matcher m = FORM.matcher(text.strip());
        if (!m.matches()) {
            throw new IllegalArgumentException("Cannot read condition '" + text + "'");
        }
        return new Check(m.group(2), m.group(1) != null, m.group(3) == null ? "!=" : m.group(3),
                m.group(4) == null ? 0 : Double.parseDouble(m.group(4)));
    }

    /**
     * @param facts what is the case
     * @return whether it holds
     */
    public boolean holds(Facts facts) {
        double v = facts.value(subject);
        boolean is = switch (test) {
            case ">=" -> v >= value;
            case "<=" -> v <= value;
            case "<" -> v < value;
            case ">" -> v > value;
            case "=" -> v == value;
            default -> v != value;
        };
        return is != negated;
    }

    /** @return the attribute or skill this asks for, to show the player; null if it is not about one */
    public String talent() {
        return test.equals(">=") && !negated && !subject.contains(":") && !subject.equals("coin") && !subject.equals("renown") ? subject : null;
    }
}
