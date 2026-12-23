package dev.dynasty.rpg.crime;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.random.RandomGenerator;

/**
 * What people keep in their barrels and chests.
 *
 * @param stashes what can be found, by kind of stash
 * @param kinds which kind of stash stands in a building, by what the building is for
 * @param worth pence, by item
 */
public record Loot(Map<String, Stash> stashes, Map<String, String> kinds, Map<String, Integer> worth) {
    /** The stash in a building nobody gave a thought. */
    public static final String ANY = "house";
    /** Outlaws' barrels. */
    public static final String CAMP = "camp";
    /** Whatever was left behind in a place where nobody lives any more. */
    public static final String RUIN = "ruin";

    /**
     * One thing that may be in there.
     *
     * @param item item id
     * @param weight how likely it is, compared to the others
     * @param least fewest of it
     * @param most most of it
     */
    public record Find(String item, int weight, int least, int most) {
        /** Checks the numbers. */
        public Find {
            if (weight < 1 || least < 1 || most < least) {
                throw new IllegalArgumentException("Nobody can find " + least + " to " + most + " of " + item);
            }
        }
    }

    /**
     * Things kept together.
     *
     * @param least fewest kinds of things
     * @param most most kinds of things
     * @param finds what it can be
     */
    public record Stash(int least, int most, List<Find> finds) {
        /** Defensive copy. */
        public Stash {
            finds = List.copyOf(finds);
            if (least < 0 || most < least || most > finds.size()) {
                throw new IllegalArgumentException("A stash cannot hold " + least + " to " + most + " of " + finds.size() + " things");
            }
        }

        /**
         * @param dice dice
         * @return what is in there this time, by item; nothing comes up twice
         */
        public Map<String, Integer> roll(RandomGenerator dice) {
            Map<String, Integer> out = new TreeMap<>();
            List<Find> left = new ArrayList<>(finds);
            for (int n = dice.nextInt(least, most + 1); n > 0; n--) {
                int at = dice.nextInt(left.stream().mapToInt(Find::weight).sum());
                int i = 0;
                while (at >= left.get(i).weight) {
                    at -= left.get(i++).weight;
                }
                Find f = left.remove(i);
                out.put(f.item, dice.nextInt(f.least, f.most + 1));
            }
            return out;
        }
    }

    /** Defensive copies; every item needs a price, or stealing it would cost nothing. */
    public Loot {
        stashes = Map.copyOf(stashes);
        kinds = Map.copyOf(kinds);
        worth = Map.copyOf(worth);
        for (String needed : List.of(ANY, CAMP, RUIN)) {
            if (!stashes.containsKey(needed)) {
                throw new IllegalArgumentException("Nothing is known about the stash '" + needed + "'");
            }
        }
        for (String kind : kinds.values()) {
            if (!stashes.containsKey(kind)) {
                throw new IllegalArgumentException("Nothing is known about the stash '" + kind + "'");
            }
        }
        for (Stash s : stashes.values()) {
            for (Find f : s.finds) {
                if (!worth.containsKey(f.item)) {
                    throw new IllegalArgumentException("Nobody knows what '" + f.item + "' is worth");
                }
            }
        }
    }

    /**
     * @param function what a building is for
     * @return the kind of stash that stands in it
     */
    public String kind(String function) {
        return kinds.getOrDefault(function, ANY);
    }

    /**
     * @param goods things, by item
     * @return pence they are worth together
     */
    public long worth(Map<String, Integer> goods) {
        return goods.entrySet().stream().mapToLong(e -> (long) worth.getOrDefault(e.getKey(), 1) * e.getValue()).sum();
    }
}
