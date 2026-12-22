package dev.dynasty.rpg.story;

import dev.dynasty.content.Trait;
import dev.dynasty.rpg.character.Attribute;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * An answer that may or may not convince. The player sees the odds before choosing.
 *
 * @param way how one tries
 * @param hard value of the attribute at which the odds are even
 * @param otherwise node to go to if it fails
 * @param cost what happens if it fails
 */
public record Gamble(Way way, int hard, String otherwise, List<Deed> cost) {
    /** Nothing is ever certain. */
    public static final int LEAST = 5;
    /** Nothing is ever hopeless. */
    public static final int MOST = 95;

    /** Defensive copy. */
    public Gamble {
        cost = List.copyOf(cost);
    }

    /** Ways to win somebody over. Each leans on another strength, and works better on some people than on others. */
    public enum Way {
        /** Kind words. */
        FLATTERY(Attribute.PRESENCE, Map.of(Trait.AMBITIOUS, 12, Trait.WRATHFUL, 6, Trait.HONOURABLE, -10, Trait.SCHOLARLY, -8, Trait.CAUTIOUS, -6)),
        /** Good arguments. */
        REASON(Attribute.INTELLECT, Map.of(Trait.SCHOLARLY, 15, Trait.PATIENT, 10, Trait.CAUTIOUS, 10, Trait.WRATHFUL, -12, Trait.GREEDY, 4)),
        /** A hand on the hilt. */
        THREAT(Attribute.MIGHT, Map.of(Trait.CAUTIOUS, 15, Trait.GREEDY, 6, Trait.WRATHFUL, -20, Trait.HONOURABLE, -15, Trait.PATIENT, -8, Trait.CRUEL, 5)),
        /** The plain truth, which weighs as much as the word of whoever tells it. */
        HONESTY(Attribute.WILL, Map.of(Trait.HONOURABLE, 15, Trait.GENEROUS, 10, Trait.PATIENT, 5, Trait.CRUEL, -10, Trait.GREEDY, -8));

        private final Attribute attribute;
        private final Map<Trait, Integer> leaning;

        Way(Attribute attribute, Map<Trait, Integer> leaning) {
            this.attribute = attribute;
            this.leaning = leaning;
        }

        /** @return what it takes */
        public Attribute attribute() {
            return attribute;
        }

        /**
         * @param t a trait
         * @return by how much it changes the odds, in per cent
         */
        public int leaning(Trait t) {
            return leaning.getOrDefault(t, 0);
        }

        /** @return name in data and language files */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * @param facts what is the case; {@code relation} and {@code trait:...} are about whoever is to be convinced
     * @return the odds, in per cent
     */
    public int odds(Facts facts) {
        double sum = 50 + 8 * (facts.value(way.attribute().key()) - hard) + facts.value("relation") / 5;
        for (Trait t : Trait.values()) {
            if (facts.value("trait:" + t.name().toLowerCase(Locale.ROOT)) > 0) {
                sum += way.leaning(t);
            }
        }
        if (way == Way.HONESTY) {
            sum += facts.value("honour") / 4;
        }
        return Math.clamp(Math.round(sum), LEAST, MOST);
    }
}
