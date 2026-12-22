package dev.dynasty.rpg.character;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * What the player decided before setting out.
 *
 * @param name given name
 * @param culture culture they grew up in, as an id
 * @param background background id
 * @param look appearance number, 0 to {@link #LOOKS} - 1
 * @param spent points spent per attribute, {@link #POINTS} in all
 */
public record Creation(String name, String culture, String background, int look, Map<Attribute, Integer> spent) {
    /** Points to spend. */
    public static final int POINTS = 6;
    /** No attribute can start higher. */
    public static final int CEILING = 8;
    /** Longest name. */
    public static final int NAME = 24;
    /** Appearances to choose from. */
    public static final int LOOKS = 8;

    /** Defensive copy. */
    public Creation {
        spent = spent.isEmpty() ? Map.of() : java.util.Collections.unmodifiableMap(new EnumMap<>(spent));
    }

    /**
     * Checks it. The choice comes from a client, which can send anything.
     *
     * @param rules content
     * @return what is wrong, or empty
     */
    public Optional<String> problem(dev.dynasty.rpg.RpgContent rules) {
        if (name.isBlank() || name.length() > NAME || !name.equals(name.strip())
                || !name.codePoints().allMatch(c -> Character.isLetter(c) || c == ' ' || c == '\'' || c == '-')) {
            return Optional.of("name");
        }
        Background b = rules.backgrounds().get(background);
        if (b == null) {
            return Optional.of("background");
        }
        if (look < 0 || look >= LOOKS) {
            return Optional.of("look");
        }
        int sum = 0;
        for (Attribute a : Attribute.values()) {
            int points = spent.getOrDefault(a, 0);
            if (points < 0 || Attribute.ORDINARY + b.attributes().getOrDefault(a, 0) + points > CEILING) {
                return Optional.of("attributes");
            }
            sum += points;
        }
        return sum == POINTS ? Optional.empty() : Optional.of("attributes");
    }
}
