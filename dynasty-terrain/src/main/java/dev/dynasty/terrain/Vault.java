package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * The Vault of the Drowned Bell: a mound with a sealed door, and the halls far below it. The template is cut into tiles,
 * because it is larger than a structure template may be.
 *
 * @param x block x of the mound's middle
 * @param z block z of the mound's middle
 * @param y ground plane around the mound
 * @param turns clockwise quarter turns; the door faces south before turning
 * @param pieces tiles of the template
 */
public record Vault(int x, int z, int y, int turns, List<SitePlan.Piece> pieces) {
    /** Radius of level ground around the mound. */
    static final int PLATEAU = 19;
    static final int FALLOFF = 16;
    private static final int[] SIN = {0, 1, 0, -1};

    /** Defensive copy. */
    public Vault {
        pieces = List.copyOf(pieces);
    }

    /** What the search needs to know about the land. */
    interface Lie {
        /** Surface plane, or a negative number where the ground is unfit: wet, or too near a road. */
        double fit(int x, int z);
    }

    /**
     * Finds a gentle, dry place a short walk from the village, away from roads, with the door looking back towards it.
     */
    static Vault find(SettlementInfo home, List<SettlementInfo> sites, Blueprints kit, Lie lie) {
        double best = Double.MAX_VALUE;
        int[] at = {home.site().x() + 300, home.site().z()};
        for (int r = 260; r <= 520; r += 20) {
            for (int k = 0; k < 40; k++) {
                double a = (k + (r / 20 & 1) * 0.5) * Math.PI / 20;
                int x = home.site().x() + (int) Math.round(r * StrictMath.sin(a));
                int z = home.site().z() + (int) Math.round(r * StrictMath.cos(a));
                double unrest = unrest(x, z, sites, home, lie);
                double score = unrest * 40 + Math.abs(r - 320);
                if (score < best) {
                    best = score;
                    at = new int[] {x, z};
                }
            }
        }
        int dx = home.site().x() - at[0];
        int dz = home.site().z() - at[1];
        int turns = Math.abs(dx) > Math.abs(dz) ? dx < 0 ? 1 : 3 : dz > 0 ? 0 : 2;
        int y = (int) Math.max(Waterways.SEA + 2, Math.round(Math.abs(lie.fit(at[0], at[1]))));
        return new Vault(at[0], at[1], y, turns, pieces(kit, at[0], at[1], y, turns));
    }

    private static double unrest(int x, int z, List<SettlementInfo> sites, SettlementInfo home, Lie lie) {
        for (SettlementInfo s : sites) {
            double d = StrictMath.hypot(s.site().x() - x, s.site().z() - z);
            if (d < (s == home ? 240 : 230)) {
                return 1e9;
            }
        }
        double lo = 1e9;
        double hi = -1e9;
        for (int dz = -40; dz <= 40; dz += 10) {
            for (int dx = -40; dx <= 40; dx += 10) {
                double h = lie.fit(x + dx, z + dz);
                if (h < Waterways.SEA + 2) {
                    return 1e9;
                }
                if (dx * dx + dz * dz < 900) {
                    lo = Math.min(lo, h);
                    hi = Math.max(hi, h);
                }
            }
        }
        return hi - lo;
    }

    private static List<SitePlan.Piece> pieces(Blueprints kit, int x, int z, int y, int turns) {
        List<SitePlan.Piece> out = new ArrayList<>();
        for (Blueprint b : kit.all()) {
            if (!b.function().equals("vault")) {
                continue;
            }
            Anchor corner = b.anchors().stream().filter(a -> a.kind().equals("tile")).findFirst().orElseThrow();
            // The tile anchor holds the offset of the tile's corner from the mound's middle.
            int x0 = corner.x();
            int z0 = corner.z();
            int x1 = x0 + b.width() - 1;
            int z1 = z0 + b.depth() - 1;
            out.add(new SitePlan.Piece(b, x + Math.min(turnX(x0, z0, turns), turnX(x1, z1, turns)),
                    z + Math.min(turnZ(x0, z0, turns), turnZ(x1, z1, turns)), y, turns, Look.PLAIN));
        }
        if (out.isEmpty()) {
            throw new IllegalStateException("The vault has no tiles");
        }
        return out;
    }

    private static int turnX(int dx, int dz, int turns) {
        return dx * SIN[turns + 1 & 3] - dz * SIN[turns];
    }

    private static int turnZ(int dx, int dz, int turns) {
        return dx * SIN[turns] + dz * SIN[turns + 1 & 3];
    }

    /**
     * @param kind kind of place
     * @return every such place in the halls, in the order the template lists them
     */
    public List<Spot> spots(String kind) {
        List<Spot> out = new ArrayList<>();
        for (SitePlan.Piece p : pieces) {
            for (Anchor a : p.blueprint().anchors()) {
                if (a.kind().equals(kind)) {
                    out.add(p.spot(a));
                }
            }
        }
        return out;
    }

    /**
     * @param kind kind of place
     * @return the one such place
     */
    public Spot spot(String kind) {
        List<Spot> all = spots(kind);
        if (all.size() != 1) {
            throw new IllegalStateException(all.size() + " places are marked " + kind);
        }
        return all.get(0);
    }

    /**
     * @param bx block x
     * @param by block y
     * @param bz block z
     * @return whether a block belongs to the halls below
     */
    public boolean holds(int bx, int by, int bz) {
        for (SitePlan.Piece p : pieces) {
            if (bx >= p.x() && bx <= p.maxX() && bz >= p.z() && bz <= p.maxZ()) {
                return by >= p.y() - p.blueprint().sink() && by < y - 2;
            }
        }
        return false;
    }
}
