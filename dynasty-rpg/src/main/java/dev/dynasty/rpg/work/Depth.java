package dev.dynasty.rpg.work;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Who lives in one kind of place under the land, and what there is to be had for getting to the end of it.
 *
 * @param kind which kind, as the terrain calls it: {@code vault}, {@code barrow} and so on
 * @param title what it is called
 * @param hue colour of its magic, as the effects know it
 * @param front who stands in front
 * @param back who stands behind them; the same people if they know no better
 * @param chief who holds the hall
 * @param lord whom it all belongs to
 * @param award piece with a history that lies in the first hoard of this kind somebody opens
 */
public record Depth(String kind, String title, String hue, String front, String back, Guard chief, Lord lord, String award) {
    /**
     * Somebody with a name.
     *
     * @param role who they are
     * @param name what they are called
     */
    public record Guard(String role, String name) {
    }

    /**
     * Whoever everything belongs to.
     *
     * @param role who they are
     * @param names what they are called, one place after the other
     * @param help who comes when they call
     * @param perils what they do besides swinging a weapon
     * @param calls shares of their health at which they call, highest first
     */
    public record Lord(String role, List<String> names, String help, List<Peril> perils, List<Double> calls) {
        /** Defensive copies. */
        public Lord {
            names = List.copyOf(names);
            perils = List.copyOf(perils);
            calls = List.copyOf(calls);
        }
    }

    /** Dangers that show where they will strike before they do. */
    public enum Shape {
        /** Rings of force run outwards along the floor; one jumps over them. */
        RINGS,
        /** The floor bursts where somebody stood a moment ago. */
        CHASE,
        /** Four lines of bursts run outwards from whoever calls them. */
        CROSS,
        /** One line of bursts runs at somebody. */
        LANCE,
        /** Everything bursts but the ground close to whoever calls it. */
        HALO,
        /** The roof comes down in pieces. */
        RAIN,
        /** They are somewhere else all of a sudden, and where they stood it bursts. */
        BLINK
    }

    /**
     * One of them.
     *
     * @param below share of health below which it begins
     * @param shape what it is
     * @param every ticks between two of them
     * @param count how many at once
     */
    public record Peril(double below, Shape shape, int every, int count) {
    }

    /**
     * How much tougher everybody is than the first of their kind.
     *
     * @param tier how hard the place is, 1 to 4
     * @return a factor
     */
    public static double toughness(int tier) {
        return 0.8 + 0.2 * tier;
    }

    /**
     * What lies in a strongbox, besides whatever has a history.
     *
     * @param tier how hard the place is, 1 to 4
     * @param last whether it is the hoard at the end
     * @return coin in pence
     */
    public static long coin(int tier, boolean last) {
        return last ? 900 + 900L * tier : 300 + 250L * tier;
    }

    /**
     * @param tier how hard the place is, 1 to 4
     * @param last whether it is the hoard at the end
     * @return bars of imperial steel in a strongbox
     */
    public static int steel(int tier, boolean last) {
        return last ? 1 + tier : tier / 2;
    }

    /**
     * @param depths all there are
     * @return what lies in their hoards
     */
    public static java.util.Set<String> awards(Map<String, Depth> depths) {
        return depths.values().stream().map(Depth::award).collect(Collectors.toSet());
    }
}
