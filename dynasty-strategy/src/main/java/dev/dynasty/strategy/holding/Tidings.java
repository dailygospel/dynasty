package dev.dynasty.strategy.holding;

import java.util.List;

/**
 * Something worth telling the lord of a holding.
 *
 * @param day when
 * @param kind what sort of news
 * @param args details, by kind
 */
public record Tidings(long day, Kind kind, List<String> args) {
    /** Sorts of news. */
    public enum Kind {
        /** {0} function: a building is finished. */
        BUILT,
        /** {0} function: a building no longer does what it is for. */
        BROKEN,
        /** {0} function: it does so again. */
        MENDED,
        /** {0} matter: something waits for an answer. */
        ASKED,
        /** {0} matter, {1} choice, {2} outcome, {3} who decided if it was not the lord. */
        SETTLED,
        /** The people are close to open revolt. */
        UNREST,
        /** The chest cannot pay for the buildings and the feasts. */
        UNPAID;

        /** @return name in language files */
        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Defensive copy. */
    public Tidings {
        args = List.copyOf(args);
    }
}
