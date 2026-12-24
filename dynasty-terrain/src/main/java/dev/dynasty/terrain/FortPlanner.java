package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;

/**
 * Draws up the castles of the fourth edition. {@link CastlePlanner} put the same keep into the same kind of rectangle
 * every time; here castles run from a tower house in a tight wall to two rings of wall one inside the other.
 */
final class FortPlanner extends GroundPlan {
    static final int REACH = 84;
    private static final double FARTHEST = 66;
    /** Steps from the wall's middle to the first building. */
    private static final int INNER = 4;
    /** Half the width of an inner ward, its depth, and how far its gate is from the heart of the castle. */
    private static final int WARD = 16;
    private static final int WARD_DEPTH = 36;
    private static final int WARD_FRONT = 10;

    /** Kinds of castles. */
    enum Kind {
        /** A few buildings pressed into a small wall. */
        TIGHT,
        /** A keep of stone in a yard fenced with timber. */
        BAILEY,
        /** A wall that follows the lie of the land. */
        BENT,
        /** A wide yard behind a moat. */
        MOATED,
        /** A ward within a ward, each with a gate of its own. */
        DOUBLE
    }

    /** What kind of castle to draw. */
    record Plan(Kind kind, String keep, String gate, String tower) {
        private static final List<String> KEEPS = List.of("castle/keep", "castle/keep_tall", "castle/keep_broad", "castle/keep_round");

        static Plan any(SplittableRandom rng) {
            Kind kind = Kind.values()[rng.nextInt(5)];
            return new Plan(kind, KEEPS.get(kind == Kind.TIGHT ? rng.nextInt(2) * 2 + 1 : kind == Kind.DOUBLE ? new int[] {0, 1, 3}[rng.nextInt(3)] : rng.nextInt(4)),
                    new String[] {"castle/gatehouse", "town/gatehouse_b", "town/gatehouse_c"}[rng.nextInt(3)],
                    new String[] {"castle/corner_tower", "castle/corner_tower_b", "town/corner_tower_d"}[rng.nextInt(3)]);
        }

        /** How much two castles would have in common. */
        double like(Plan o) {
            boolean stone = kind != Kind.BAILEY && o.kind != Kind.BAILEY;
            return (kind == o.kind ? 4 : 0) + (keep.equals(o.keep) ? 3 : 0) + (stone && gate.equals(o.gate) ? 2 : 0) + (stone && tower.equals(o.tower) ? 1 : 0);
        }
    }

    private final Plan plan;

    private FortPlanner(Plan plan, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        super(REACH, kit, rng, palette);
        this.plan = plan;
    }

    /**
     * @param side where the gate is
     * @return a castle, or null if none could be drawn
     */
    static GroundPlan draw(Plan plan, int side, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        for (int i = 0; i < 3000; i++) {
            FortPlanner c = new FortPlanner(plan, kit, rng.split(), palette);
            if (c.build(side)) {
                return c;
            }
        }
        return null;
    }

    private boolean build(int side) {
        corners = outline(side);
        int edge = plan.kind == Kind.MOATED ? MOAT_TO : 4;
        double far = Arrays.stream(corners).mapToDouble(c -> Math.hypot(Math.abs(c[0]) + edge, Math.abs(c[1]) + edge)).max().orElseThrow();
        List<Edge> edges = edges(corners);
        if (far > FARTHEST || !edges.stream().allMatch(e -> fits(e.to() - e.from() - 9))) {
            return false;
        }
        ring = (int) Math.ceil(far) + 4;
        Integer[] gates = new Integer[edges.size()];
        Edge front = edges.stream().filter(e -> e.side() == side).max((p, q) -> Integer.compare(p.line(), q.line())).orElseThrow();
        if (front.to() - front.from() < 24) {
            return false;
        }
        int at = rng.nextInt(front.from() + 12, front.to() - 11);
        if (!gated(front, at)) {
            return false;
        }
        gates[edges.indexOf(front)] = at;
        survey();
        // Straight in, or once around a corner.
        int turn = plan.kind == Kind.DOUBLE ? rng.nextInt(WARD_FRONT + 9, front.line() - 8)
                : Math.abs(at) < 6 ? 0 : rng.nextInt(0, Math.max(1, front.line() - 22));
        List<int[]> street = new ArrayList<>(List.of(spin(at, front.line() + (plan.kind == Kind.MOATED ? MOAT_TO + 2 : 7), side), spin(at, turn, side)));
        if (at != 0) {
            street.add(spin(0, turn, side));
            if (turn != 0) {
                street.add(new int[] {0, 0});
            }
        }
        ways.add(new Way(side, at, street));
        street(street, 2, Ground.ROAD);
        int yard = plan.kind == Kind.TIGHT || plan.kind == Kind.DOUBLE ? 10 : 18 + rng.nextInt(30);
        for (int z = -7; z <= 7; z++) {
            for (int x = -7; x <= 7; x++) {
                if (x * x + z * z < yard) {
                    pave(x, z, x, z, Ground.ROAD);
                }
            }
        }
        if (plan.kind == Kind.BAILEY) {
            walls("palisade", corners, edges, gates, "palisade/corner_tower", null);
        } else {
            walls("castle", plan.gate, corners, edges, gates, plan.tower, plan.kind == Kind.TIGHT ? null : "town/" + (rng.nextBoolean() ? "mural_tower" : "mural_tower_b"));
            // The stair to the walls starts behind the gatehouse.
            int[] a = spin(at - 7, front.line() - 6, side);
            int[] b = spin(at + 7, front.line() - 8, side);
            pave(a[0], a[1], b[0], b[1], Ground.TRACK);
        }
        // Nothing is built before the door of a tower.
        for (Plot p : List.copyOf(plots)) {
            if (p.blueprint().function().equals("tower")) {
                for (int k = 0; k < 2; k++) {
                    int x = p.doorX() + k * SiteFrame.DX[p.turns()];
                    int z = p.doorZ() + k * SiteFrame.DZ[p.turns()];
                    pave(x, z, x, z, Ground.TRACK);
                }
            }
        }
        if (plan.kind == Kind.MOATED) {
            moat();
        }
        Look roofed = palette.landmark();
        if (plan.kind == Kind.DOUBLE ? !ward(side, roofed) : !lodge(kit.get(plan.keep), roofed)) {
            return false;
        }
        List<String> rest = new ArrayList<>(List.of("castle/barracks", "castle/stable", "castle/forge"));
        if (plan.kind == Kind.MOATED || plan.kind == Kind.DOUBLE) {
            rest.add(rng.nextBoolean() ? "village/chapel" : "castle/stable");
        }
        Collections.shuffle(rest, new Random(rng.nextLong()));
        rest.addFirst("castle/great_hall");
        for (String name : rest) {
            if (!lodge(kit.get(name), roofed)) {
                return false;
            }
        }
        if (!well()) {
            return false;
        }
        for (Plot p : List.copyOf(plots)) {
            if (p.blueprint().id().endsWith(plan.keep) || rest.stream().anyMatch(n -> p.blueprint().id().endsWith(n))) {
                tread(p.doorX(), p.doorZ());
            }
        }
        yards();
        for (int z = -REACH; z <= REACH; z++) {
            for (int x = -REACH; x <= REACH; x++) {
                if (at(x, z) == Ground.WILD && within(x, z, 2)) {
                    set(x, z, Ground.VERGE);
                }
            }
        }
        return connected() && plots.stream().filter(p -> p.blueprint().function().equals("hall")).allMatch(this::openBehind);
    }

    private int[][] outline(int side) {
        if (plan.kind == Kind.DOUBLE) {
            // Before the inner ward and on one side of it there is room for buildings; elsewhere only a passage.
            boolean left = rng.nextBoolean();
            int[] low = spin(-(left ? 36 + rng.nextInt(9) : 26 + rng.nextInt(4)), -(WARD_DEPTH - WARD_FRONT + 10 + rng.nextInt(3)), side);
            int[] high = spin(left ? 26 + rng.nextInt(4) : 36 + rng.nextInt(9), 32 + rng.nextInt(12), side);
            return between(low, high);
        }
        int[] r = new int[4];
        int cut = 0;
        for (int k = 0; k < 4; k++) {
            r[k] = switch (plan.kind) {
                case TIGHT -> 18 + rng.nextInt(9);
                case BAILEY -> 24 + rng.nextInt(16);
                case BENT -> 26 + rng.nextInt(20);
                case MOATED -> 24 + rng.nextInt(16);
                case DOUBLE -> throw new IllegalStateException();
            };
        }
        if (plan.kind == Kind.BENT) {
            cut = new int[] {0b0001, 0b0010, 0b0100, 0b1000, 0b0101, 0b1010}[rng.nextInt(6)];
        } else if (plan.kind == Kind.BAILEY) {
            cut = rng.nextInt(16);
        }
        int[] n = new int[8];
        for (int k = 0; k < 8; k++) {
            n[k] = plan.kind == Kind.BAILEY ? 9 + new int[] {4, 5, 8, 9}[rng.nextInt(4)] : 17 + rng.nextInt(12);
        }
        return TownPlanner.notched(r, n, cut);
    }

    /** The corners of a rectangle, clockwise. */
    private static int[][] between(int[] a, int[] b) {
        return TownPlanner.box(-Math.min(a[0], b[0]), Math.max(a[0], b[0]), -Math.min(a[1], b[1]), Math.max(a[1], b[1]));
    }

    /** The inner ring of wall round the heart of the castle, with the keep across its yard. */
    private boolean ward(int side, Look roofed) {
        int[][] inner = between(spin(-WARD, WARD_FRONT - WARD_DEPTH, side), spin(WARD, WARD_FRONT, side));
        List<Edge> edges = edges(inner);
        Edge front = edges.stream().filter(e -> e.side() == side).findFirst().orElseThrow();
        if (!gated(front, 0)) {
            return false;
        }
        Integer[] gates = new Integer[4];
        gates[edges.indexOf(front)] = 0;
        walls("castle", plan.gate.equals("town/gatehouse_b") ? "castle/gatehouse" : "town/gatehouse_b", inner, edges, gates, plan.tower, null);
        Blueprint keep = kit.get(plan.keep);
        block(keep, -(keep.width() / 2), WARD_FRONT - WARD_DEPTH + INNER + keep.depth() - 1, side, roofed);
        int[] a = spin(-7, WARD_FRONT - 6, side);
        int[] b = spin(7, WARD_FRONT - 8, side);
        pave(a[0], a[1], b[0], b[1], Ground.TRACK);
        for (int z = inner[0][1]; z <= inner[2][1]; z++) {
            for (int x = inner[0][0]; x <= inner[2][0]; x++) {
                if (at(x, z) == Ground.WILD) {
                    set(x, z, Ground.VERGE);
                }
            }
        }
        return true;
    }

    /** Servants sweep between the buttresses at the back of the hall, so there has to be a way round it. */
    private boolean openBehind(Plot p) {
        int back = p.blueprint().depth() + 1;
        int x = p.doorX() - back * SiteFrame.DX[p.turns()];
        int z = p.doorZ() - back * SiteFrame.DZ[p.turns()];
        return walk().contains((z + REACH) * (2 * REACH + 1) + x + REACH);
    }

    private boolean well() {
        Blueprint well = kit.get(plan.kind == Kind.MOATED && rng.nextBoolean() ? "town/old_tree" : "village/well");
        for (int i = 0; i < 400; i++) {
            int x = rng.nextInt(-20, 21);
            int z = rng.nextInt(-20, 21);
            if (within(x, z, INNER) && within(x + well.width(), z + well.depth(), INNER) && all(x - 1, z - 1, x + well.width(), z + well.depth(), Ground.WILD)) {
                put(well, x, z, 0, palette.base());
                return true;
            }
        }
        return false;
    }

    private void yards() {
        List<String> kinds = List.of("town/yard_wood", "town/yard_goods", "town/yard_beds", "town/yard_wash", "town/yard_tree");
        int left = plan.kind == Kind.TIGHT ? 3 : 5 + rng.nextInt(5);
        for (int i = 0; i < 700 && left > 0; i++) {
            Blueprint b = kit.get(kinds.get(rng.nextInt(kinds.size())));
            int turns = rng.nextInt(4);
            int x = rng.nextInt(-55, 56);
            int z = rng.nextInt(-55, 56);
            int mx = x + b.sizeX(turns);
            int mz = z + b.sizeZ(turns);
            if (within(x, z, INNER) && within(mx, mz, INNER) && within(x, mz, INNER) && within(mx, z, INNER) && all(x - 1, z - 1, mx, mz, Ground.WILD)) {
                put(b, x, z, turns, palette.base());
                left--;
            }
        }
    }

    /** Puts a building with its back near a wall. */
    private boolean lodge(Blueprint b, Look look) {
        List<int[]> fit = new ArrayList<>();
        int least = b.function().equals("hall") ? INNER + 1 : INNER;
        int closest = INNER + 3;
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
                    while (closest > least && !within(bx, bz, closest - 1)) {
                        closest--;
                    }
                    fit.add(new int[] {x, z, turns});
                }
            }
        }
        if (fit.isEmpty()) {
            return false;
        }
        int[] f = fit.get(rng.nextInt(fit.size()));
        Plot p = put(b, f[0], f[1], f[2], look);
        // Two steps of paving before the door, which also keeps the next building off it.
        int dx = SiteFrame.DX[p.turns()];
        int dz = SiteFrame.DZ[p.turns()];
        pave(p.doorX() - Math.abs(dz), p.doorZ() - Math.abs(dx), p.doorX() + Math.abs(dz) + dx, p.doorZ() + Math.abs(dx) + dz, Ground.TRACK);
        return true;
    }

    private boolean free(Blueprint b, int x, int z, int turns) {
        int mx = x + b.sizeX(turns) - 1;
        int mz = z + b.sizeZ(turns) - 1;
        if (!within(x, z, INNER - 1) || !within(mx, mz, INNER - 1) || !within(x, mz, INNER - 1) || !within(mx, z, INNER - 1) || !all(x, z, mx, mz, Ground.WILD)) {
            return false;
        }
        Plot p = new Plot(b, x, z, turns, Look.PLAIN);
        for (int k = 0; k < 3; k++) {
            int dx = p.doorX() + k * SiteFrame.DX[turns];
            int dz = p.doorZ() + k * SiteFrame.DZ[turns];
            if (at(dx, dz) == Ground.BUILDING || !within(dx, dz, INNER - 1)) {
                return false;
            }
        }
        return true;
    }
}
