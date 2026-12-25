package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Draws up the castles of the fifth edition. Those of {@link FortPlanner} were smaller than the towns they guard and mostly
 * grass; these stand on a mound, all of stone, with a great keep that looks down an avenue to the gate and a paved court before
 * its steps. Everything else is lodged along the walls.
 */
final class StrongholdPlanner extends GroundPlan {
    static final int REACH = 84;
    private static final double FARTHEST = 74;
    /** Steps from the wall's middle to the first building. */
    private static final int INNER = 5;
    /** How far the front of the keep and the ends of the court are from the heart of the castle. */
    private static final int COURT = 9;
    private static final int COURT_WIDE = 13;
    private static final int WATER_FROM = 9;
    private static final int WATER_TO = 12;
    /** What a lord may build on. */
    private static final int LOT_WIDE = 19;
    private static final int LOT_DEEP = 15;

    /** Kinds of castles. */
    enum Kind {
        /** Gate, avenue, court and keep in one line. */
        ROYAL,
        /** Behind a moat, with a causeway to the gate. */
        MOATED,
        /** Corners drawn in, so that there is a tower wherever one looks. */
        STEPPED,
        /** The keep stands to one side, and whoever comes in has to turn to face it. */
        FLANKED
    }

    /** What kind of castle to draw. */
    record Plan(Kind kind, String keep, String gate, String tower, String mural) {
        private static final List<String> KEEPS = List.of("castle/keep_royal", "castle/keep_crown", "castle/keep_palace", "castle/keep_drum");

        static Plan any(SplittableRandom rng) {
            Kind kind = Kind.values()[rng.nextInt(4)];
            // Round the two largest keeps there is no room left for water.
            return new Plan(kind, KEEPS.get(rng.nextInt(kind == Kind.MOATED ? 2 : 4)), "bastion/gatehouse" + new String[] {"", "_b", "_c"}[rng.nextInt(3)],
                    "bastion/corner_tower" + new String[] {"", "_b", "_c"}[rng.nextInt(3)], "bastion/mural_tower" + (rng.nextBoolean() ? "" : "_b"));
        }

        /** How much two castles would have in common. */
        double like(Plan o) {
            return (kind == o.kind ? 2 : 0) + (keep.equals(o.keep) ? 4 : 0) + (gate.equals(o.gate) ? 2 : 0) + (tower.equals(o.tower) ? 2 : 0);
        }
    }

    private final Plan plan;

    private StrongholdPlanner(Plan plan, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        super(REACH, kit, rng, palette);
        this.plan = plan;
        tower = 6;
        gate = 11;
    }

    /**
     * @param side where the gate is
     * @return a castle of that plan, or a straight one with the same keep if there is no room for it
     */
    static GroundPlan draw(Plan plan, int side, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        // A stepped wall round a large keep leaves so little room that now and then nothing fits: about one try in a thousand.
        // A straight one always finds a way.
        for (Plan p : List.of(plan, new Plan(Kind.ROYAL, plan.keep, plan.gate, plan.tower, plan.mural))) {
            for (int i = 0; i < 6000; i++) {
                StrongholdPlanner c = new StrongholdPlanner(p, kit, rng.split(), palette);
                if (c.build(side)) {
                    return c;
                }
            }
        }
        throw new IllegalStateException("No room for " + plan);
    }

    private boolean build(int side) {
        Blueprint keep = kit.get(plan.keep);
        int faces = plan.kind == Kind.FLANKED ? side + (rng.nextBoolean() ? 1 : 3) & 3 : side;
        corners = outline(side, faces, keep);
        int edge = plan.kind == Kind.MOATED ? WATER_TO - 3 : tower;
        double far = Arrays.stream(corners).mapToDouble(c -> Math.hypot(Math.abs(c[0]) + edge, Math.abs(c[1]) + edge)).max().orElseThrow();
        List<Edge> edges = edges(corners);
        if (far > FARTHEST || !edges.stream().allMatch(e -> e.to() - e.from() > 2 * tower && fits(e.to() - e.from() - 2 * tower - 1))) {
            return false;
        }
        ring = (int) Math.ceil(far) + 4;
        Integer[] gates = new Integer[edges.size()];
        Edge front = edges.stream().filter(e -> e.side() == side).max((p, q) -> Integer.compare(p.line(), q.line())).orElseThrow();
        int at = plan.kind == Kind.ROYAL ? 0 : rng.nextInt(-9, 10);
        if (!gated(front, at)) {
            return false;
        }
        gates[edges.indexOf(front)] = at;
        survey();
        avenue(side, at, front.line());
        int[] a = spin(-COURT_WIDE, -COURT + 1, faces);
        int[] b = spin(COURT_WIDE, COURT - 1, faces);
        court(a, b);
        walls("bastion", plan.gate, corners, edges, gates, plan.tower, plan.mural);
        // The stair to the walls starts behind the gatehouse.
        a = spin(at - 12, front.line() - 9, side);
        b = spin(at + 11, front.line() - 11, side);
        pave(a[0], a[1], b[0], b[1], Ground.TRACK);
        for (Plot p : List.copyOf(plots)) {
            // Nothing is built before the door of a tower.
            if (p.blueprint().function().equals("tower")) {
                pave(p.doorX(), p.doorZ(), p.doorX() + SiteFrame.DX[p.turns()], p.doorZ() + SiteFrame.DZ[p.turns()], Ground.TRACK);
            }
        }
        if (plan.kind == Kind.MOATED) {
            // Wide enough for a cart and the guards on either side of it.
            a = spin(at - 6, front.line() + WATER_FROM, side);
            b = spin(at + 6, front.line() + WATER_TO, side);
            pave(a[0], a[1], b[0], b[1], Ground.ROAD);
            moat(WATER_FROM, WATER_TO);
            // Its corners are rounded off where the road comes by.
            for (int z = -REACH; z <= REACH; z++) {
                for (int x = -REACH; x <= REACH; x++) {
                    if (at(x, z) == Ground.MOAT && Math.hypot(x, z) > ring - 5) {
                        set(x, z, Ground.WILD);
                    }
                }
            }
        }
        Look roofed = palette.landmark();
        int[] low = spin(-(keep.width() / 2), -COURT - keep.depth() + 1, faces);
        int[] high = spin(-(keep.width() / 2) + keep.width() - 1, -COURT, faces);
        if (!all(low[0], low[1], high[0], high[1], Ground.WILD) || !cornersWithin(low, high, INNER - 1)) {
            return false;
        }
        block(keep, -(keep.width() / 2), -COURT, faces, roofed);
        colours(side, at, front.line(), faces);
        if (!lodge(kit.get("castle/great_hall_b"), roofed, true) || !lot() || !lot() || !lodge(kit.get("castle/barracks"), roofed, false)) {
            return false;
        }
        if (!lodge(kit.get("castle/stable"), roofed, false) || !lodge(kit.get("castle/forge"), roofed, false)) {
            return false;
        }
        // The rest is as rich as there is room for.
        if (!lodge(kit.get("town/church_" + (rng.nextBoolean() ? "b" : "c")), roofed, true) && !lodge(kit.get("village/chapel"), roofed, true)) {
            return false;
        }
        lodge(kit.get("castle/barracks"), roofed, false);
        yard(kit.get("castle/training_yard"), 1);
        yard(kit.get("castle/garden"), 2);
        if (!well()) {
            return false;
        }
        for (Plot p : List.copyOf(plots)) {
            if (List.of("hall", "barracks", "stable", "smithy", "church", "chapel").contains(p.blueprint().function())) {
                tread(p.doorX(), p.doorZ());
            }
        }
        for (String name : List.of("town/yard_wood", "town/yard_goods", "town/yard_beds", "town/yard_wash", "town/yard_tree")) {
            yard(kit.get(name), 1 + rng.nextInt(2));
        }
        for (int z = -REACH; z <= REACH; z++) {
            for (int x = -REACH; x <= REACH; x++) {
                if (at(x, z) == Ground.WILD && within(x, z, 2)) {
                    set(x, z, Ground.VERGE);
                }
            }
        }
        return connected() && plots.stream().filter(p -> p.blueprint().function().equals("hall")).allMatch(this::openBehind);
    }

    /** Behind the keep there is just room for its back; elsewhere as much as the mound allows. */
    private int[][] outline(int side, int faces, Blueprint keep) {
        int[] r = new int[4];
        for (int k = 0; k < 4; k++) {
            r[k] = 36 + rng.nextInt(15);
        }
        r[side] = 32 + rng.nextInt(12);
        r[faces + 2 & 3] = COURT + keep.depth() + INNER + 1 + rng.nextInt(4);
        int[] n = new int[8];
        for (int k = 0; k < 8; k++) {
            n[k] = 17 + rng.nextInt(8);
        }
        int cut = plan.kind == Kind.STEPPED ? new int[] {0b0011, 0b0110, 0b1100, 0b1001, 0b0101, 0b1010, 0b0001, 0b0100}[rng.nextInt(8)] : 0;
        if (plan.kind == Kind.ROYAL) {
            r[side + 1 & 3] = r[side + 3 & 3];
        }
        return TownPlanner.notched(new int[] {r[1], r[3], r[2], r[0]}, n, cut);
    }

    /** The way in: straight to the court, or once around a corner. */
    private void avenue(int side, int at, int line) {
        int turn = at == 0 ? 0 : COURT - 4;
        List<int[]> street = new ArrayList<>(List.of(spin(at, line + (plan.kind == Kind.MOATED ? WATER_TO + 2 : 10), side), spin(at, turn, side)));
        if (at != 0) {
            street.add(spin(0, turn, side));
            street.add(new int[] {0, 0});
        }
        ways.add(new Way(side, at, street));
        street(street, 2, Ground.ROAD);
        int[] a = spin(at - 3, line - 9, side);
        int[] b = spin(at + 3, 0, side);
        for (int z = Math.min(a[1], b[1]); z <= Math.max(a[1], b[1]); z++) {
            for (int x = Math.min(a[0], b[0]); x <= Math.max(a[0], b[0]); x++) {
                set(x, z, Ground.HIGHWAY);
            }
        }
    }

    private void court(int[] a, int[] b) {
        for (int z = Math.min(a[1], b[1]); z <= Math.max(a[1], b[1]); z++) {
            for (int x = Math.min(a[0], b[0]); x <= Math.max(a[0], b[0]); x++) {
                set(x, z, Ground.PLAZA);
            }
        }
    }

    /** Banners at the corners of the court and along the avenue, and two stone lords at the foot of the steps. */
    private void colours(int side, int at, int line, int faces) {
        Blueprint pole = kit.get("castle/standard");
        Look look = palette.base();
        for (int s : new int[] {-1, 1}) {
            block(pole, s * (COURT_WIDE - 1) - 1, COURT - 1, faces, look);
            Blueprint lord = kit.get("town/statue");
            int[] p = spin(s * (COURT_WIDE + 4) - 2, -COURT + 1, faces);
            int[] q = spin(s * (COURT_WIDE + 4) + 2, -COURT + 5, faces);
            if (all(p[0], p[1], q[0], q[1], Ground.WILD)) {
                Plot stone = block(lord, s * (COURT_WIDE + 4) - 2, -COURT + 5, faces, look);
                pave(stone.doorX(), stone.doorZ(), stone.doorX(), stone.doorZ(), Ground.TRACK);
            }
            for (int d = line - 15; d > COURT + 4; d -= 8) {
                p = spin(at + 5 * s - 1, d, side);
                q = spin(at + 5 * s + 1, d - 2, side);
                if (all(p[0], p[1], q[0], q[1], Ground.WILD)) {
                    block(pole, at + 5 * s - 1, d, side, look);
                }
            }
        }
    }

    /** Servants sweep between the buttresses at the back of the hall, so there has to be a way round it. */
    private boolean openBehind(Plot p) {
        int back = p.blueprint().depth() + 1;
        int x = p.doorX() - back * SiteFrame.DX[p.turns()];
        int z = p.doorZ() - back * SiteFrame.DZ[p.turns()];
        return walk().contains((z + REACH) * (2 * REACH + 1) + x + REACH);
    }

    private boolean well() {
        Blueprint well = kit.get("village/well");
        for (int i = 0; i < 600; i++) {
            int x = rng.nextInt(-34, 35);
            int z = rng.nextInt(-34, 35);
            if (open(x - 1, z - 1, x + well.width(), z + well.depth())) {
                put(well, x, z, 0, palette.base());
                return true;
            }
        }
        return false;
    }

    /** Puts something without a door wherever there is still grass. */
    private void yard(Blueprint b, int count) {
        for (int i = 0; i < 400 && count > 0; i++) {
            int turns = rng.nextInt(4);
            int x = rng.nextInt(-60, 61);
            int z = rng.nextInt(-60, 61);
            if (open(x - 1, z - 1, x + b.sizeX(turns), z + b.sizeZ(turns))) {
                put(b, x, z, turns, palette.base());
                count--;
            }
        }
    }

    /** Keeps a plot free for the lord's own plans. */
    private boolean lot() {
        for (int i = 0; i < 500; i++) {
            boolean turned = rng.nextBoolean();
            int w = turned ? LOT_DEEP : LOT_WIDE;
            int d = turned ? LOT_WIDE : LOT_DEEP;
            int x = rng.nextInt(-50, 51);
            int z = rng.nextInt(-50, 51);
            // Along a wall, so that it does not break up what is left.
            boolean edge = !cornersWithin(new int[] {x - 3, z - 3}, new int[] {x + w + 2, z + d + 2}, INNER);
            if (edge && open(x - 1, z - 1, x + w, z + d)) {
                for (int dz = 0; dz < d; dz++) {
                    for (int dx = 0; dx < w; dx++) {
                        set(x + dx, z + dz, Ground.VERGE);
                    }
                }
                lots.add(new SitePlan.Lot(x, z, w, d));
                return true;
            }
        }
        return false;
    }

    /** Whether a rectangle is untouched and inside the walls. */
    private boolean open(int x0, int z0, int x1, int z1) {
        return cornersWithin(new int[] {x0, z0}, new int[] {x1, z1}, INNER - 2) && all(x0, z0, x1, z1, Ground.WILD);
    }

    private boolean cornersWithin(int[] a, int[] b, int by) {
        return within(a[0], a[1], by) && within(b[0], b[1], by) && within(a[0], b[1], by) && within(b[0], a[1], by);
    }

    /**
     * Puts a building with its back near a wall.
     *
     * @param grand whether it wants to be seen from the court instead of standing wherever there is room
     */
    private boolean lodge(Blueprint b, Look look, boolean grand) {
        List<int[]> fit = new ArrayList<>();
        int least = b.function().equals("hall") ? INNER + 1 : INNER;
        int closest = INNER + 4;
        for (int turns = 0; turns < 4; turns++) {
            int w = b.sizeX(turns);
            int d = b.sizeZ(turns);
            for (int z = -60; z <= 60; z++) {
                for (int x = -60; x <= 60; x++) {
                    int bx = turns == 1 ? x + w - 1 : turns == 3 ? x : x + w / 2;
                    int bz = turns == 0 ? z : turns == 2 ? z + d - 1 : z + d / 2;
                    if (!within(bx, bz, least - 1) || within(bx, bz, closest) || !free(b, x, z, turns)) {
                        continue;
                    }
                    fit.add(new int[] {x, z, turns});
                }
            }
        }
        if (fit.isEmpty()) {
            return false;
        }
        int[] f = fit.get(rng.nextInt(fit.size()));
        for (int k = 0; grand && k < 12; k++) {
            int[] o = fit.get(rng.nextInt(fit.size()));
            if (toCourt(b, o) < toCourt(b, f)) {
                f = o;
            }
        }
        Plot p = put(b, f[0], f[1], f[2], look);
        // Two steps of paving before the door, which also keeps the next building off it.
        int dx = SiteFrame.DX[p.turns()];
        int dz = SiteFrame.DZ[p.turns()];
        pave(p.doorX() - Math.abs(dz), p.doorZ() - Math.abs(dx), p.doorX() + Math.abs(dz) + dx, p.doorZ() + Math.abs(dx) + dz, Ground.TRACK);
        return true;
    }

    private static double toCourt(Blueprint b, int[] f) {
        Plot p = new Plot(b, f[0], f[1], f[2], Look.PLAIN);
        return Math.hypot(p.doorX(), p.doorZ());
    }

    private boolean free(Blueprint b, int x, int z, int turns) {
        int mx = x + b.sizeX(turns) - 1;
        int mz = z + b.sizeZ(turns) - 1;
        if (!cornersWithin(new int[] {x, z}, new int[] {mx, mz}, INNER - 1) || !all(x, z, mx, mz, Ground.WILD)) {
            return false;
        }
        Plot p = new Plot(b, x, z, turns, Look.PLAIN);
        for (int k = 0; k < 3; k++) {
            int dx = p.doorX() + k * SiteFrame.DX[turns];
            int dz = p.doorZ() + k * SiteFrame.DZ[turns];
            if (at(dx, dz) == Ground.BUILDING || !within(dx, dz, INNER - 1) || lots.stream().anyMatch(l -> l.holds(dx, dz))) {
                return false;
            }
        }
        return true;
    }
}
