package dev.dynasty.terrain;

import dev.dynasty.strategy.worldgen.SettlementType;

/**
 * The ground a settlement claims before anything is built on it.
 *
 * @param info settlement
 * @param plateau radius of level ground
 * @param ring radius of the road that skirts the walls; 0 where roads run straight to the centre
 * @param gate distance from the centre to the outside of a gate; 0 without walls
 * @param gates which sides have gates, clockwise from south: bit 0 south (+z), 1 west (-x), 2 north (-z), 3 east (+x)
 */
record SiteFrame(SettlementInfo info, int plateau, int ring, int gate, int gates) {
    static final int[] DX = {0, -1, 0, 1};
    static final int[] DZ = {1, 0, -1, 0};
    /** Width of the slope between a plateau and wild land. */
    static final int FALLOFF = 34;

    static SiteFrame of(SettlementInfo info, double towardsX, double towardsZ) {
        SettlementType type = info.site().type();
        return switch (type) {
            case TOWN -> new SiteFrame(info, 104, 98, 70, 0b1111);
            case CASTLE -> {
                int best = 0;
                for (int s = 1; s < 4; s++) {
                    if (DX[s] * towardsX + DZ[s] * towardsZ > DX[best] * towardsX + DZ[best] * towardsZ + 1e-9) {
                        best = s;
                    }
                }
                yield new SiteFrame(info, 58, 52, 34, 1 << best);
            }
            case VILLAGE -> new SiteFrame(info, 48, 0, 0, 0);
        };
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
