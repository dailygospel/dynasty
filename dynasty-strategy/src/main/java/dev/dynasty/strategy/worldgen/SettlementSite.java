package dev.dynasty.strategy.worldgen;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.id.RegionId;
import dev.dynasty.strategy.id.SettlementId;
import java.util.Map;
import java.util.TreeMap;

/**
 * Where a settlement stands and what its land gives. Fixed for the whole campaign; the living settlement is
 * {@code dev.dynasty.strategy.realm.Settlement}.
 *
 * @param id settlement id
 * @param type settlement type
 * @param x block x of the centre
 * @param z block z of the centre
 * @param groundY height of the levelled ground
 * @param region region it stands in
 * @param marketTown nearest town by road, where it trades; a town's own id for towns
 * @param capacity people the land and walls support
 * @param yields units per worker-day by good, zero entries omitted
 */
public record SettlementSite(SettlementId id, SettlementType type, int x, int z, int groundY, RegionId region,
                             SettlementId marketTown, int capacity, Map<DynastyId, Double> yields) {
    /** Sorted defensive copy. */
    public SettlementSite {
        yields = java.util.Collections.unmodifiableMap(new TreeMap<>(yields));
    }

    SettlementSite withMarketTown(SettlementId town) {
        return new SettlementSite(id, type, x, z, groundY, region, town, capacity, yields);
    }
}
