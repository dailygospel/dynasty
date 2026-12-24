package dev.dynasty.terrain;

import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.List;

/**
 * The ground a settlement claims before anything is built on it.
 *
 * @param info settlement
 * @param plateau radius of level ground
 * @param ring radius of the road that skirts the walls; 0 where roads run straight to the centre
 * @param gate distance from the centre to the outside of a gate; 0 without walls
 * @param gates which sides have gates, clockwise from south: bit 0 south (+z), 1 west (-x), 2 north (-z), 3 east (+x)
 * @param palette what it is built with
 * @param drawn walls, streets and houses if they were drawn up beforehand, otherwise null
 */
record SiteFrame(SettlementInfo info, int plateau, int ring, int gate, int gates, Looks.Palette palette, GroundPlan drawn) {
    static final int[] DX = {0, -1, 0, 1};
    static final int[] DZ = {1, 0, -1, 0};
    /** Width of the slope between a plateau and wild land. */
    static final int FALLOFF = 34;

    /** Before the third edition everything was built of the same. */
    static final Looks.Palette PLAIN = new Looks.Palette(Look.PLAIN, List.of("white"), List.of("drawn"), "drawn");

    static SiteFrame of(SettlementInfo info, double towardsX, double towardsZ) {
        SettlementType type = info.site().type();
        return switch (type) {
            case TOWN -> new SiteFrame(info, 104, 98, 70, 0b1111, PLAIN, null);
            case CASTLE -> {
                int best = 0;
                for (int s = 1; s < 4; s++) {
                    if (DX[s] * towardsX + DZ[s] * towardsZ > DX[best] * towardsX + DZ[best] * towardsZ + 1e-9) {
                        best = s;
                    }
                }
                yield new SiteFrame(info, 58, 52, 34, 1 << best, PLAIN, null);
            }
            case VILLAGE -> new SiteFrame(info, 48, 0, 0, 0, PLAIN, null);
        };
    }

    /** The same place with a plan and materials of its own. */
    SiteFrame with(Looks.Palette built, GroundPlan plan) {
        // A plan that knows its own size gets as much level ground as it needs.
        return plan == null || plan.ring == 0 ? new SiteFrame(info, plateau, ring, gate, gates, built, plan)
                : new SiteFrame(info, plan.ring + 6, plan.ring, gate, gates, built, plan);
    }

    /** The same place on a mound. */
    SiteFrame raised(int by) {
        SettlementSite s = info.site();
        SettlementSite up = new SettlementSite(s.id(), s.type(), s.x(), s.z(), s.groundY() + by, s.region(), s.marketTown(), s.capacity(), s.yields());
        return new SiteFrame(new SettlementInfo(up, info.name(), info.culture(), info.ruined()), plateau, ring, gate, gates, palette, drawn);
    }

    /** Its gates and the streets behind them; empty without walls. */
    List<GroundPlan.Way> ways() {
        if (drawn != null) {
            return drawn.ways;
        }
        List<GroundPlan.Way> out = new ArrayList<>();
        for (int s = 0; s < 4; s++) {
            if ((gates >> s & 1) != 0) {
                out.add(new GroundPlan.Way(s, 0, List.of(new int[] {DX[s] * gate, DZ[s] * gate})));
            }
        }
        return out;
    }

    int x() {
        return info.site().x();
    }

    int z() {
        return info.site().z();
    }

    int groundY() {
        return info.site().groundY();
    }
}
