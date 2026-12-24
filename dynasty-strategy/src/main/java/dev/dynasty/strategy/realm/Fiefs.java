package dev.dynasty.strategy.realm;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;

/** Finds land a crown can give to somebody who has just sworn to it. */
public final class Fiefs {
    private Fiefs() {
    }

    /**
     * @param state world
     * @param map continent
     * @param kingdom crown that gives
     * @param wish village the new vassal has earned a claim to
     * @param near place it should not be far from
     * @return a village nobody loses their last land over: the one wished for if possible, else the nearest; empty if the
     *     realm has none to spare
     */
    public static Optional<Settlement> village(StateView state, ContinentMap map, KingdomId kingdom, SettlementId wish, SettlementId near) {
        return spare(state, map, kingdom, SettlementType.VILLAGE, wish, near, Set.of());
    }

    /**
     * @param state world
     * @param map continent
     * @param kingdom crown that gives
     * @param type castle or town
     * @param near place it should not be far from
     * @param kept places that are not to be given away
     * @return one that is not the crown's own seat and that nobody loses their last land over; the nearest, or empty if the
     *     realm has none to spare
     */
    public static Optional<Settlement> seat(StateView state, ContinentMap map, KingdomId kingdom, SettlementType type, SettlementId near,
                                            Set<SettlementId> kept) {
        return spare(state, map, kingdom, type, near, near, kept);
    }

    private static Optional<Settlement> spare(StateView state, ContinentMap map, KingdomId kingdom, SettlementType type, SettlementId wish, SettlementId near,
                                              Set<SettlementId> kept) {
        SettlementSite here = map.site(near);
        SettlementId capital = state.kingdoms().get(kingdom).capital();
        return state.holdings(kingdom).stream().filter(s -> s.type() == type && (type == SettlementType.VILLAGE || !s.id().equals(capital)))
                .filter(s -> !kept.contains(s.id()) && !state.clans().get(s.owner()).player() && state.holdings(s.owner()).size() > 1)
                .min(Comparator.comparing((Settlement s) -> !s.id().equals(wish))
                        .thenComparingDouble(s -> StrictMath.hypot(map.site(s.id()).x() - here.x(), map.site(s.id()).z() - here.z()))
                        .thenComparing(Settlement::id));
    }
}
