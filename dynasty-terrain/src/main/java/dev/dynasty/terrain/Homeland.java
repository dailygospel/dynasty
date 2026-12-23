package dev.dynasty.terrain;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.List;

/**
 * The corner of the continent where a wanderer's story begins: a village, with everything the opening chapter needs within
 * a morning's walk. Decided by things that never change during a campaign, so it is the same every time a save is opened.
 *
 * @param home village the wanderer arrives in
 * @param town nearest town
 * @param castle nearest castle
 * @param neighbour second village
 * @param camp place of interest where the Rook camps
 * @param den place of interest where Gerard Vane hides
 */
public record Homeland(SettlementId home, SettlementId town, SettlementId castle, SettlementId neighbour, int camp, int den) {
    /** Culture of the first kingdom. */
    public static final DynastyId CULTURE = DynastyId.parse("dynasty:ostrane");

    static Homeland pick(ContinentMap map, List<SettlementInfo> sites) {
        Homeland best = null;
        double least = Double.MAX_VALUE;
        for (SettlementInfo s : sites) {
            if (s.site().type() != SettlementType.VILLAGE || s.ruined()) {
                continue;
            }
            SettlementInfo town = near(sites, s, SettlementType.TOWN);
            SettlementInfo castle = near(sites, s, SettlementType.CASTLE);
            SettlementInfo other = near(sites, s, SettlementType.VILLAGE);
            List<Integer> dens = hideouts(map, s);
            double walk = apart(s, town) + 0.7 * apart(s, castle) + 0.7 * apart(s, other);
            walk += apart(map, s, dens.get(0)) + 0.5 * apart(map, s, dens.get(1));
            // Any village serves if the Ostrane have none, but it takes a very short walk to beat their country.
            walk += s.culture().equals(CULTURE) ? 0 : 1e6;
            if (walk < least) {
                least = walk;
                best = new Homeland(s.site().id(), town.site().id(), castle.site().id(), other.site().id(), dens.get(0), dens.get(1));
            }
        }
        if (best == null) {
            throw new IllegalStateException("The continent has no living village");
        }
        return best;
    }

    private static SettlementInfo near(List<SettlementInfo> sites, SettlementInfo from, SettlementType type) {
        return sites.stream().filter(s -> s != from && s.site().type() == type && !s.ruined())
                .min(java.util.Comparator.comparingDouble((SettlementInfo s) -> apart(from, s)
                        * (s.culture().equals(from.culture()) ? 1 : 1.6)).thenComparing(s -> s.site().id()))
                .orElseThrow(() -> new IllegalStateException("The continent has no second " + type));
    }

    /** Outlaw hideouts, nearest first, but none on the village's doorstep. */
    private static List<Integer> hideouts(ContinentMap map, SettlementInfo from) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < map.pointsOfInterest().size(); i++) {
            if (map.pointsOfInterest().get(i).kind() == PointOfInterest.Kind.BANDIT_HIDEOUT) {
                out.add(i);
            }
        }
        if (out.size() < 2) {
            throw new IllegalStateException("The continent has fewer than two hideouts");
        }
        out.sort(java.util.Comparator.comparingDouble((Integer i) -> apart(map, from, i) + (apart(map, from, i) < 180 ? 1e5 : 0))
                .thenComparing(i -> i));
        return out;
    }

    private static double apart(SettlementInfo a, SettlementInfo b) {
        return StrictMath.hypot(a.site().x() - b.site().x(), a.site().z() - b.site().z());
    }

    private static double apart(ContinentMap map, SettlementInfo a, int place) {
        PointOfInterest p = map.pointsOfInterest().get(place);
        return StrictMath.hypot(a.site().x() - p.x(), a.site().z() - p.z());
    }
}
