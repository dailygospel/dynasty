package dev.dynasty.strategy.realm;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Region;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.TreeMap;

/** Works out which realm controls a region. */
public final class Territory {
    private Territory() {
    }

    /**
     * @param map continent
     * @param state campaign state
     * @param region region
     * @return the realm with the most settlement weight inside the region, or that of the nearest settlement; null if
     *     every settlement lies in ruins
     */
    public static KingdomId controller(ContinentMap map, StateView state, Region region) {
        TreeMap<KingdomId, Integer> weight = new TreeMap<>();
        KingdomId nearest = null;
        double best = Double.MAX_VALUE;
        for (Settlement s : state.settlements().values()) {
            if (s.ruined()) {
                continue;
            }
            SettlementSite site = map.site(s.id());
            if (site.region().equals(region.id())) {
                weight.merge(state.kingdomOf(s), s.type().weight(), Integer::sum);
            }
            double dx = site.x() - region.x();
            double dz = site.z() - region.z();
            if (dx * dx + dz * dz < best) {
                best = dx * dx + dz * dz;
                nearest = state.kingdomOf(s);
            }
        }
        KingdomId top = nearest;
        int most = 0;
        for (var e : weight.entrySet()) {
            if (e.getValue() > most) {
                most = e.getValue();
                top = e.getKey();
            }
        }
        return top;
    }
}
