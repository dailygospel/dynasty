package dev.dynasty.strategy.holding;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * What it takes to have something built.
 *
 * @param goods materials in whole units, by good
 * @param fromStores how much of that the lord already has, by good
 * @param toBuy how much of the rest merchants nearby can sell, by good
 * @param materials pence for what has to be bought
 * @param wages pence for the builders
 * @param hours strategic ticks until it is done
 * @param lacking what nobody nearby can sell, by good
 */
public record Quote(Map<String, Integer> goods, Map<String, Integer> fromStores, Map<String, Integer> toBuy, long materials, long wages, int hours,
                    Map<String, Integer> lacking) {
    /** Sorted defensive copies. */
    public Quote {
        goods = Collections.unmodifiableMap(new TreeMap<>(goods));
        fromStores = Collections.unmodifiableMap(new TreeMap<>(fromStores));
        toBuy = Collections.unmodifiableMap(new TreeMap<>(toBuy));
        lacking = Collections.unmodifiableMap(new TreeMap<>(lacking));
    }

    /** @return pence altogether */
    public long total() {
        return materials + wages;
    }
}
