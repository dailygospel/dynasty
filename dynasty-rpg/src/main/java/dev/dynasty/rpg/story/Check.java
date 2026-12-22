package dev.dynasty.rpg.story;

import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Skill;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A condition written as text: {@code flag:met}, {@code !flag:met}, {@code quest:bell = 2}, {@code coin >= 500}.
 *
 * @param subject what is asked about
 * @param negated whether the answer is turned around
 * @param test comparison; {@code !=} against 0 if none was written
 * @param value what it is compared with
 */
public record Check(String subject, boolean negated, String test, double value) {
    /** Attributes and skills, by name. */
    static final Set<String> TALENTS = Stream.concat(Arrays.stream(Attribute.values()).map(Attribute::key), Arrays.stream(Skill.values()).map(Skill::key))
            .collect(Collectors.toUnmodifiableSet());
    private static final Set<String> STANDING = Set.of("coin", "renown", "honour", "influence", "relation", "merit");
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

    /** @return the attribute or skill this asks for; null if it is not about one */
    public String talent() {
        return test.equals(">=") && !negated && TALENTS.contains(subject) ? subject : null;
    }

    /** @return whether the player should be told what it takes: a talent, coin, or some kind of standing */
    public boolean isPrice() {
        return test.equals(">=") && !negated && (TALENTS.contains(subject) || STANDING.contains(subject));
    }
}
