package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The side of a walled place from which it is stormed: a gate and the straight walls to its left and right. Places on it
 * are given by {@code u}, along the outer face of the wall from the middle of the gate, and {@code v}, from that face into
 * the place, both in blocks.
 *
 * @param gate gatehouse
 * @param x middle of the gate on the outer face of the wall
 * @param z middle of the gate on the outer face of the wall
 * @param inX way into the place
 * @param inZ way into the place
 * @param base height at which somebody stands before the gate
 * @param high from there to where people stand on the wall; 0 if nobody can
 * @param thick from the outer face of the wall to the inner one
 * @param out how far the gatehouse stands out before the wall
 * @param passage half the width of the way through the gatehouse
 * @param headroom its height
 * @param left walls to the left as seen by whoever comes in, from the gate outwards
 * @param right walls to the right, from the gate outwards
 */
public record Curtain(SitePlan.Piece gate, double x, double z, int inX, int inZ, int base, int high, int thick, int out, double passage, int headroom,
                      List<SitePlan.Piece> left, List<SitePlan.Piece> right) {
    /** Blocks of wall that trebuchets bring down. */
    public static final int GAP = 6;
    /** Layers of a wall above the one people stand on: the parapet. */
    private static final int PARAPET = 2;
    /** Whoever builds a gatehouse against a wall may leave a little room between them. */
    private static final int SLACK = 3;

    /** Defensive copies. */
    public Curtain {
        left = List.copyOf(left);
        right = List.copyOf(right);
    }

    /**
     * Finds the gate somebody would storm who comes from a certain side.
     *
     * @param plan a place
     * @param dx way from where they come to the middle of the place
     * @param dz way from where they come to the middle of the place
     * @return the gate and the walls beside it; null if the place has neither
     */
    public static Curtain facing(SitePlan plan, double dx, double dz) {
        SitePlan.Piece gate = plan.pieces().stream().filter(p -> p.blueprint().function().equals("gate"))
                .max(Comparator.comparingDouble((SitePlan.Piece p) -> -SiteFrame.DX[p.turns()] * dx - SiteFrame.DZ[p.turns()] * dz)
                        .thenComparingInt(SitePlan.Piece::x).thenComparingInt(SitePlan.Piece::z)).orElse(null);
        return gate == null ? null : of(plan, gate);
    }

    private static Curtain of(SitePlan plan, SitePlan.Piece gate) {
        int side = gate.turns();
        int inX = -SiteFrame.DX[side];
        int inZ = -SiteFrame.DZ[side];
        // As if the wall had no thickness and stood where the gatehouse begins; what is beside it tells where it really is.
        Curtain raw = new Curtain(gate, middle(gate, side, true), middle(gate, side, false), inX, inZ, 0, 0, 0, 0, 0, 0, List.of(), List.of());
        List<SitePlan.Piece> walls = plan.pieces().stream().filter(p -> p.turns() == side && p.blueprint().function().equals("wall")).toList();
        double half = gate.blueprint().width() / 2.0;
        List<SitePlan.Piece> right = raw.run(walls, half, 1);
        List<SitePlan.Piece> left = raw.run(walls, half, -1);
        SitePlan.Piece wall = !right.isEmpty() ? right.getFirst() : !left.isEmpty() ? left.getFirst() : null;
        int out = wall == null ? (gate.blueprint().depth() - 5) / 2 : (int) Math.round(raw.low(wall, false));
        boolean walk = wall != null && wall.blueprint().height() >= 8;
        boolean bastion = gate.blueprint().width() > 20;
        return new Curtain(gate, raw.x + inX * out, raw.z + inZ * out, inX, inZ, gate.y() + 1, walk ? wall.blueprint().height() - PARAPET - wall.blueprint().sink() : 0,
                wall == null ? 5 : wall.blueprint().depth(), out, bastion ? 2.5 : 3.5, bastion ? 6 : 5, left, right);
    }

    /** Middle of a piece's outer face. */
    private static double middle(SitePlan.Piece p, int side, boolean x) {
        int out = x ? SiteFrame.DX[side] : SiteFrame.DZ[side];
        int lo = x ? p.x() : p.z();
        int hi = (x ? p.maxX() : p.maxZ()) + 1;
        return out > 0 ? hi : out < 0 ? lo : (lo + hi) / 2.0;
    }

    /** Pieces that follow one another without a tower between them. */
    private List<SitePlan.Piece> run(List<SitePlan.Piece> walls, double from, int way) {
        List<SitePlan.Piece> out = new ArrayList<>();
        double end = from;
        boolean more = true;
        while (more) {
            more = false;
            for (SitePlan.Piece p : walls) {
                double near = way > 0 ? low(p, true) : -high(p);
                double v = low(p, false);
                if (!out.contains(p) && near >= end - 0.1 && near <= end + (out.isEmpty() ? SLACK : 0.1) && v >= 0 && v <= gate.blueprint().depth()) {
                    out.add(p);
                    end = way > 0 ? high(p) : -low(p, true);
                    more = true;
                    break;
                }
            }
        }
        return out;
    }

    private double low(SitePlan.Piece p, boolean along) {
        return along ? Math.min(u(p.x(), p.z()), u(p.maxX() + 1, p.maxZ() + 1)) : Math.min(v(p.x(), p.z()), v(p.maxX() + 1, p.maxZ() + 1));
    }

    private double high(SitePlan.Piece p) {
        return Math.max(u(p.x(), p.z()), u(p.maxX() + 1, p.maxZ() + 1));
    }

    // ---- where things are

    /**
     * @param px blocks east
     * @param pz blocks south
     * @return blocks along the wall
     */
    public double u(double px, double pz) {
        return -(px - x) * inZ + (pz - z) * inX;
    }

    /**
     * @param px blocks east
     * @param pz blocks south
     * @return blocks into the place; negative outside
     */
    public double v(double px, double pz) {
        return (px - x) * inX + (pz - z) * inZ;
    }

    /**
     * @param u along the wall
     * @param v into the place
     * @return blocks east
     */
    public double x(double u, double v) {
        return x - inZ * u + inX * v;
    }

    /**
     * @param u along the wall
     * @param v into the place
     * @return blocks south
     */
    public double z(double u, double v) {
        return z + inX * u + inZ * v;
    }

    /** @return half the width of the gatehouse */
    public double towers() {
        return gate.blueprint().width() / 2.0;
    }

    /** @return blocks from the outer face of the wall to where the passage ends */
    public int deep() {
        return gate.blueprint().depth() - out;
    }

    /** @return where the walls to either side begin and end along the wall, near end first; empty if nobody can stand on them */
    public List<double[]> stretches() {
        List<double[]> all = new ArrayList<>();
        if (high > 0) {
            if (!left.isEmpty()) {
                all.add(new double[] {high(left.getFirst()), low(left.getLast(), true)});
            }
            if (!right.isEmpty()) {
                all.add(new double[] {low(right.getFirst(), true), high(right.getLast())});
            }
        }
        return all;
    }

    /** @return where the wall is weakest: the middle, along the wall, of what trebuchets aim at; not a number if there is no wall */
    public double weak() {
        double l = left.isEmpty() ? 0 : -low(left.getLast(), true);
        double r = right.isEmpty() ? 0 : high(right.getLast());
        List<SitePlan.Piece> longer = r >= l ? right : left;
        if (longer.isEmpty()) {
            return Double.NaN;
        }
        double near = r >= l ? low(longer.getFirst(), true) : -high(longer.getFirst());
        double far = Math.max(l, r);
        // Away from the gatehouse, whose archers would have their say, but not so far that nobody finds it.
        double at = Math.max(near + GAP / 2.0 + 1, Math.min(near + 16, far - GAP / 2.0 - 1));
        return r >= l ? at : -at;
    }

    /** @return the pieces of wall that are damaged when the {@linkplain #weak() weak place} gives way */
    public List<SitePlan.Piece> breach() {
        double at = weak();
        List<SitePlan.Piece> out = new ArrayList<>();
        for (SitePlan.Piece p : at > 0 ? right : left) {
            if (low(p, true) < at + GAP / 2.0 + 2 && high(p) > at - GAP / 2.0 - 2) {
                out.add(p);
            }
        }
        return out;
    }
}
