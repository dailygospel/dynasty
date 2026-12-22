package dev.dynasty.simharness;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Region;
import dev.dynasty.strategy.worldgen.SettlementSite;

/** Works out which realm controls a region. */
final class Territory {
    private Territory() {
    }

    /** The realm with the most settlement weight inside the region, or that of the nearest settlement. */
    static KingdomId controller(ContinentMap map, StateView state, Region region) {
        java.util.TreeMap<KingdomId, Integer> weight = new java.util.TreeMap<>();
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
