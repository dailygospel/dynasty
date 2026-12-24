package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Draws up the towns of the fourth edition. {@link TownPlanner} made every town a walled place of one size around a
 * square in its middle; here a {@link Plan} first says how large a town grew, what it is defended with and how its edge
 * runs. The market lies off the middle, gates open wherever a road came in, and streets turn on their way.
 */
final class CityPlanner extends TownPlanner {
    private static final double FARTHEST = 93.4;
    /** Lengths a step in the wall can have, from tower to tower. */
    private static final int[] STEPS = {14, 17, 18, 19, 21, 22, 23, 24, 26, 28};

    /** How large a town grew. */
    enum Size { SMALL, MIDDLING, GREAT }

    /** What stands around it. */
    enum Defence { NOTHING, TIMBER, STONE, MOAT }

    /** How its edge runs. */
    enum Shape { UNEVEN, LONG, ELBOW, STEPPED, ROUND }

    /**
     * What kind of town to draw.
     *
     * @param gate gatehouse, for walls of stone
     */
    record Plan(Size size, Defence defence, Shape shape, String gate) {
        static Plan any(SplittableRandom rng) {
            Size size = Size.values()[rng.nextInt(3)];
            Defence defence = switch (size) {
                case SMALL -> Defence.values()[rng.nextInt(3)];
                case MIDDLING -> Defence.values()[rng.nextInt(4)];
                case GREAT -> Defence.values()[2 + rng.nextInt(2)];
            };
            return new Plan(size, defence, Shape.values()[rng.nextInt(5)], new String[] {"town/gatehouse", "town/gatehouse_b", "town/gatehouse_c"}[rng.nextInt(3)]);
        }

        /** How much two towns would have in common. */
        double like(Plan o) {
            boolean walled = defence.ordinal() >= 2 && o.defence.ordinal() >= 2;
            return (size == o.size ? 3 : 0) + (defence == o.defence ? 3 : walled ? 1 : 0) + (shape == o.shape ? 2 : 0) + (walled && gate.equals(o.gate) ? 2 : 0);
        }
    }

    private final Plan plan;

    private CityPlanner(Plan plan, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        super(Scheme.CROSSING, switch (plan.size) {
            case SMALL -> 14 + rng.nextInt(16);
            case MIDDLING -> 8 + rng.nextInt(18);
            case GREAT -> 4 + rng.nextInt(8);
        }, kit, rng, palette);
        this.plan = plan;
    }

    /** @return a town of that plan, or one of another shape if there is no room for it; null if none could be drawn */
    static GroundPlan draw(Plan plan, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        GroundPlan out = best(plan, kit, rng, palette);
        for (int i = 1; i < Shape.values().length && out == null; i++) {
            Shape other = Shape.values()[(plan.shape.ordinal() + i) % Shape.values().length];
            out = best(new Plan(plan.size, plan.defence, other, plan.gate), kit, rng, palette);
        }
        return out;
    }

    /** The best of several drafts. */
    private static GroundPlan best(Plan plan, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        CityPlanner best = null;
        int sound = 0;
        for (int i = 0; i < 160 && sound < 3; i++) {
            CityPlanner t = new CityPlanner(plan, kit, rng.split(), palette);
            if (t.build()) {
                sound++;
                if (best == null || t.houses > best.houses) {
                    best = t;
                }
            }
        }
        return best;
    }

    private boolean build() {
        corners = outline();
        if (corners == null) {
            return false;
        }
        List<Edge> edges = edges(corners);
        survey();
        square = market();
        for (int[] c : new int[][] {{square[0], square[1]}, {square[2], square[1]}, {square[0], square[3]}, {square[2], square[3]}}) {
            if (!within(c[0], c[1], 12)) {
                return false;
            }
        }
        Integer[] gates = gates(edges);
        if (gates == null) {
            return false;
        }
        boolean walled = plan.defence != Defence.NOTHING;
        for (int z = -REACH; walled && z <= REACH; z++) {
            for (int x = -REACH; x <= REACH; x++) {
                if (within(x, z, LANE) && !within(x, z, BLOCKS)) {
                    set(x, z, Ground.TRACK);
                }
            }
        }
        pave(square[0], square[1], square[2], square[3], Ground.PLAZA);
        for (Way w : ways) {
            street(w.street(), 3, Ground.HIGHWAY);
        }
        if (plan.size == Size.GREAT || plan.size == Size.MIDDLING && rng.nextBoolean()) {
            secondSquare();
        }
        if (plan.defence == Defence.TIMBER) {
            walls("palisade", corners, edges, gates, "palisade/corner_tower", null);
        } else if (walled) {
            walls("town", plan.gate, corners, edges, gates, "town/" + pick(List.of("corner_tower", "corner_tower_b", "corner_tower_c", "corner_tower_d", "corner_tower_d")),
                    "town/" + pick(List.of("mural_tower", "mural_tower_b")));
        }
        if (plan.defence == Defence.MOAT) {
            moat();
        }
        if (plan.size == Size.GREAT) {
            // Some great towns have a lord inside their walls.
            site(kit.get(pick(List.of("castle/keep_tall", "castle/keep_broad", "castle/keep_round"))), Ground.HIGHWAY, palette.landmark());
        }
        if (!landmarks()) {
            return false;
        }
        lanes();
        fill();
        if (houses < switch (plan.size) { case SMALL -> plan.defence == Defence.NOTHING ? 6 : 8; case MIDDLING -> 22; case GREAT -> plan.defence == Defence.MOAT ? 26 : 38; }) {
            return false;
        }
        centre();
        yards();
        for (int z = -REACH; z <= REACH; z++) {
            for (int x = -REACH; x <= REACH; x++) {
                if (at(x, z) == Ground.WILD && within(x, z, 0)) {
                    set(x, z, Ground.VERGE);
                }
            }
        }
        furnish();
        double far = Arrays.stream(corners).mapToDouble(c -> Math.hypot(Math.abs(c[0]) + edge(), Math.abs(c[1]) + edge())).max().orElseThrow();
        ring = (int) Math.ceil(far) + 5;
        return connected();
    }

    /** How far beyond the middle of the wall anything is built or dug. */
    private int edge() {
        return plan.defence == Defence.MOAT ? MOAT_TO : 4;
    }

    // ---- outline ----

    private int[][] outline() {
        for (int i = 0; i < 100; i++) {
            int[] r = new int[4];
            if (plan.shape == Shape.LONG) {
                int across = rng.nextInt(2) * 2;
                for (int k = 0; k < 4; k++) {
                    r[k] = (k & 2) == across ? size(44, 60, 60, 82, 74, 88) : size(24, 30, 30, 42, 42, 54);
                }
            } else {
                for (int k = 0; k < 4; k++) {
                    r[k] = size(29, 46, 38, 68, 56, 86);
                }
            }
            int cut = switch (plan.shape) {
                case UNEVEN, LONG -> 0;
                case ELBOW -> 1 << rng.nextInt(4);
                case STEPPED -> new int[] {0b0101, 0b1010, 0b0011, 0b0110, 0b1100, 0b1001, 0b0111, 0b1110}[rng.nextInt(8)];
                case ROUND -> 0b1111;
            };
            List<int[]> out = new ArrayList<>();
            int[][] c = box(r[0], r[1], r[2], r[3]);
            for (int k = 0; k < 4; k++) {
                corner(out, c[k], k, (cut >> k & 1) == 0 ? 0 : plan.shape == Shape.ELBOW ? 1 : plan.size == Size.SMALL ? 1 : 1 + rng.nextInt(2));
            }
            int[][] all = out.toArray(int[][]::new);
            if (sound(all)) {
                return all;
            }
        }
        return null;
    }

    private int size(int... range) {
        int k = 2 * plan.size.ordinal();
        // A moat takes its share of the room there is.
        int less = plan.size == Size.GREAT && plan.defence == Defence.MOAT && range[k] > 45 ? 12 : 0;
        return rng.nextInt(range[k] - less, range[k + 1] - less + 1);
    }

    /** One corner of the wall, cut back in some steps. Corners run clockwise from the north-west. */
    private void corner(List<int[]> out, int[] c, int k, int steps) {
        int sx = -Integer.signum(c[0]);
        int sz = -Integer.signum(c[1]);
        List<int[]> way = new ArrayList<>();
        int x = c[0];
        int z = c[1];
        way.add(new int[] {x, z});
        for (int i = 0; i < steps; i++) {
            // From the wall that runs north and south inwards; every step moves the corner before it.
            int a = plan.shape == Shape.ELBOW ? size(17, 30, 26, 44, 32, 56) : STEPS[rng.nextInt(plan.size == Size.SMALL ? 4 : STEPS.length)];
            int b = plan.shape == Shape.ELBOW ? size(17, 30, 26, 44, 32, 56) : STEPS[rng.nextInt(plan.size == Size.SMALL ? 4 : STEPS.length)];
            for (int[] p : way) {
                p[1] += sz * b;
            }
            int[] last = way.getLast();
            way.add(new int[] {last[0] + sx * a, last[1]});
            way.add(new int[] {last[0] + sx * a, z});
        }
        out.addAll(k % 2 == 0 ? way : way.reversed());
    }

    private boolean sound(int[][] c) {
        for (int i = 0; i < c.length; i++) {
            int[] a = c[i];
            if (Math.hypot(Math.abs(a[0]) + edge(), Math.abs(a[1]) + edge()) > FARTHEST) {
                return false;
            }
        }
        // Clockwise and simple: the outermost walls still run the right way.
        int west = Arrays.stream(c).mapToInt(p -> p[0]).min().orElseThrow();
        int east = Arrays.stream(c).mapToInt(p -> p[0]).max().orElseThrow();
        int north = Arrays.stream(c).mapToInt(p -> p[1]).min().orElseThrow();
        int south = Arrays.stream(c).mapToInt(p -> p[1]).max().orElseThrow();
        List<Edge> edges = edges(c);
        for (int side = 0; side < 4; side++) {
            int line = switch (side) { case 0 -> south; case 1 -> -west; case 2 -> -north; default -> east; };
            int s = side;
            List<Edge> outer = edges.stream().filter(e -> e.side() == s && e.line() == line).toList();
            if (outer.size() != 1 || outer.getFirst().to() - outer.getFirst().from() < 26) {
                return false;
            }
        }
        return edges.stream().allMatch(e -> fits(e.to() - e.from() - 9));
    }

    // ---- market, gates and streets ----

    /** The market lies around the old crossing, but the crossing need not be its middle. */
    private int[] market() {
        int w = size(14, 20, 18, 34, 24, 42);
        int d = size(12, 18, 16, 24, 20, 30);
        if (rng.nextBoolean()) {
            int t = w;
            w = d;
            d = t;
        }
        int x = -rng.nextInt(6, w - 5);
        int z = -rng.nextInt(6, d - 5);
        return new int[] {x, z, x + w - 1, z + d - 1};
    }

    private Integer[] gates(List<Edge> edges) {
        Integer[] out = new Integer[edges.size()];
        int many = switch (plan.size) {
            case SMALL -> 2;
            case MIDDLING -> 2 + rng.nextInt(2);
            case GREAT -> 3 + rng.nextInt(2);
        };
        List<Integer> sides = new ArrayList<>(List.of(0, 1, 2, 3));
        while (sides.size() > many) {
            sides.remove(rng.nextInt(sides.size()));
        }
        for (int side : sides) {
            // Only the outermost wall of a side can be reached from the road.
            Edge e = edges.stream().filter(q -> q.side() == side).max((p, q) -> Integer.compare(p.line(), q.line())).orElseThrow();
            List<int[]> way = null;
            for (int i = 0; i < 40 && way == null; i++) {
                int at = rng.nextInt(e.from() + 12, e.to() - 11);
                if (gated(e, at)) {
                    out[edges.indexOf(e)] = at;
                    way = wind(side, at, e.line());
                    if (way != null) {
                        ways.add(new Way(side, at, way));
                    }
                }
            }
            if (way == null) {
                return null;
            }
        }
        return out;
    }

    /** A street from a gate to the market that turns at least once if there is any room to. */
    private List<int[]> wind(int side, int at, int line) {
        int[] p = unspin(square[0], square[1], side);
        int[] q = unspin(square[2], square[3], side);
        int left = Math.min(p[0], q[0]) + 4;
        int right = Math.max(p[0], q[0]) - 4;
        int front = Math.max(p[1], q[1]);
        List<int[]> out = new ArrayList<>();
        out.add(spin(at, line + (plan.defence == Defence.MOAT ? MOAT_TO + 2 : 8), side));
        int from = line - BLOCKS - 12;
        int room = from - (front + 9);
        if (room < 0) {
            if (at < left || at > right) {
                return null;
            }
            out.add(spin(at, 0, side));
            return out;
        }
        int turns = 1 + rng.nextInt(1 + Math.min(2, room / 17));
        int a = at;
        int slack = room - 17 * (turns - 1);
        int depth = from;
        for (int i = 0; i < turns; i++) {
            int skip = slack > 0 ? rng.nextInt(slack / (turns - i) + 1) : 0;
            slack -= skip;
            depth -= skip;
            int to = i == turns - 1 ? rng.nextInt(Math.min(left, right), Math.max(left, right) + 1) : a + (rng.nextBoolean() ? 1 : -1) * rng.nextInt(9, 24);
            int[] corner = spin(to, depth, side);
            if (to != a && Math.abs(to - a) < 8 || !within(corner[0], corner[1], 12)) {
                return null;
            }
            if (to != a) {
                out.add(spin(a, depth, side));
                out.add(corner);
            }
            a = to;
            depth -= 17;
        }
        out.add(spin(a, 0, side));
        // No long straight view from the gate to the market.
        return out.size() < 4 && line - front > 40 ? null : out;
    }

    /** A lesser square where a street turns. */
    private void secondSquare() {
        for (int i = 0; i < 8; i++) {
            List<int[]> way = ways.get(rng.nextInt(ways.size())).street();
            if (way.size() < 4) {
                continue;
            }
            int[] c = way.get(1 + rng.nextInt(2));
            int w = 6 + rng.nextInt(4);
            int d = 6 + rng.nextInt(4);
            if (within(c[0] - w, c[1] - d, 12) && within(c[0] + w, c[1] + d, 12) && within(c[0] - w, c[1] + d, 12) && within(c[0] + w, c[1] - d, 12)
                    && Math.hypot(c[0], c[1]) > 38) {
                for (int z = c[1] - d; z <= c[1] + d; z++) {
                    for (int x = c[0] - w; x <= c[0] + w; x++) {
                        set(x, z, Ground.PLAZA);
                    }
                }
                return;
            }
        }
    }
}
