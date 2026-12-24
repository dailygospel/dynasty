package dev.dynasty.strategy.holding;

import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A kind of building, by what it is for.
 *
 * @param id name in data and language files
 * @param most how many of them do any good, by the kind of settlement; where it is missing it cannot be built
 * @param plans blueprints builders can follow, by the kind of settlement, and how many times the usual cost and time each takes
 * @param goods building materials in whole units, by good
 * @param wages pence for the builders
 * @param hours strategic ticks the usual crew needs
 * @param upkeep pence a day
 * @param boons what it does
 * @param needs what somebody has to put into a building of their own for it to count, by kind of fitting; {@code roof} is
 *     floor under a roof in blocks, {@code height} is blocks from top to bottom
 */
public record BuildingType(String id, Map<SettlementType, Integer> most, Map<SettlementType, Map<String, Double>> plans, Map<String, Integer> goods, long wages, int hours,
                           long upkeep, Boons boons, Map<String, Integer> needs) {
    /** Sorted defensive copies. */
    public BuildingType {
        most = Collections.unmodifiableMap(new TreeMap<>(most));
        plans = Collections.unmodifiableMap(new TreeMap<>(plans));
        goods = Collections.unmodifiableMap(new TreeMap<>(goods));
        needs = Collections.unmodifiableMap(new TreeMap<>(needs));
    }

    /**
     * @param type kind of settlement
     * @return how many of them do any good there
     */
    public int most(SettlementType type) {
        return most.getOrDefault(type, 0);
    }

    /**
     * @param type kind of settlement
     * @return blueprints that suit it, and how many times the usual cost and time each takes
     */
    public Map<String, Double> plans(SettlementType type) {
        return plans.getOrDefault(type, Map.of());
    }
}
