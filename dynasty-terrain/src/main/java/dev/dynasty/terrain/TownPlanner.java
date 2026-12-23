package dev.dynasty.terrain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;

/**
 * Draws up a town, each unlike the next. A scheme says what kind of place it is: how its walls run, how many gates it
 * has, what shape its market square takes and how strictly the streets were laid out. Within a scheme everything else is
 * drawn by lot: main streets lead from the gates to the square, church, guild hall and inn take the best sites around
 * it, lanes divide what is left until every block can be built on, and houses fill the street fronts.
 */
final class TownPlanner extends GroundPlan {
    static final int REACH = 128;
    /** How far a wall's corner may lie from the centre, so that the road around the town stays clear of it. */
    private static final double FARTHEST = 93.4;
    /** Steps from the wall's middle to the lane behind it, and to the first house. */
    private static final int LANE = 5;
    private static final int BLOCKS = 8;
    private static final int LEAST_HOUSES = 26;

    /** Kinds of towns. */
    enum Scheme {
        /** A planted town: four gates, a square market, straight streets. */
        BASTIDE,
        /** Two gates and one long, wide street between them, which is the market. */
        HIGH_STREET,
        /** Four roads that miss each other, so that no street looks through from gate to gate. */
        CROSSING,
        /** Grown in rings: the wall cuts every corner. */
        ROUND,
        /** One corner was never built on, or belongs to the river or the lord. */
        CORNERED,
        /** Two boroughs grown together inside one stepped wall. */
        TWIN
    }

    private static final List<String> RICH = List.of("house_b", "house_b_m", "house_d", "house_d_m", "house_f", "house_f_m", "house_g", "house_g_m", "house_i",
            "house_i_m", "house_j", "house_j_m", "house_c");
    private static final List<String> COMMON = List.of("house_a", "house_a", "house_b", "house_b_m", "house_c", "house_d", "house_d_m", "house_e", "house_e_m",
            "house_h", "house_h_m");
    private static final List<String> POOR = List.of("house_a", "house_a", "house_e", "house_e_m", "house_h", "house_h_m", "house_c");
    private static final List<String> SMALL = List.of("house_h", "house_h_m", "house_a", "house_d");
    private static final List<String> RURAL = List.of("village/cottage_a", "village/cottage_a_m", "village/cottage_b", "village/cottage_b_m", "town/house_h",
            "town/house_e_m");

    private final Scheme scheme;
    /** How many fronts stay open for gardens, in a hundred. */
    private final int airy;
    /** Houses it would rather have than others, so that each town has a manner of its own. */
    private final List<String> manner;
    private static final int DEEP = 13;
    private final byte[] depth = new byte[(2 * REACH + 1) * (2 * REACH + 1)];
    private int[][] corners;
    private int houses;
    /** The market square: lowest x and z, highest x and z. */
    private int[] square;

    private TownPlanner(Scheme scheme, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        super(REACH, kit, rng, palette);
        this.scheme = scheme;
        airy = scheme == Scheme.BASTIDE ? 6 : 6 + rng.nextInt(22);
        List<String> all = new ArrayList<>(COMMON);
        all.addAll(RICH);
        manner = List.of(pick(all), pick(all), pick(all));
    }

    /**
     * @param rank the town's place among all towns; neighbours in rank get different schemes
     * @param first scheme of the first town
     * @return the best of several drafts, or null if none would do
     */
    static GroundPlan draw(int rank, int first, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        Scheme[] all = Scheme.values();
        for (int other = 0; other < all.length; other++) {
            Scheme scheme = all[(first + rank + other) % all.length];
            TownPlanner best = null;
            int sound = 0;
            for (int i = 0; i < 160 && sound < 6; i++) {
                TownPlanner t = new TownPlanner(scheme, kit, rng.split(), palette);
                if (t.build()) {
                    sound++;
                    if (best == null || t.houses > best.houses) {
                        best = t;
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    private boolean build() {
        corners = outline();
        if (corners == null) {
            return false;
        }
        List<Edge> edges = edges(corners);
        square = market();
        Integer[] gates = gates(edges);
        if (gates == null) {
            return false;
        }
        survey();
        int inner = 0;
        for (int z = -REACH; z <= REACH; z++) {
            for (int x = -REACH; x <= REACH; x++) {
                if (within(x, z, LANE) && !within(x, z, BLOCKS)) {
                    set(x, z, Ground.TRACK);
                }
                inner += within(x, z, BLOCKS) ? 1 : 0;
            }
        }
        if (inner < 7000) {
            return false;
        }
        pave(square[0], square[1], square[2], square[3], Ground.PLAZA);
        for (Way w : ways) {
            street(w.street(), 3, Ground.HIGHWAY);
        }
        String tower = "town/" + pick(List.of("corner_tower", "corner_tower", "corner_tower_b", "corner_tower_c"));
        walls("town", corners, edges, gates, tower, "town/" + pick(List.of("mural_tower", "mural_tower_b")));
        if (!landmarks()) {
            return false;
        }
        lanes();
        fill();
        if (houses < LEAST_HOUSES) {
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
        return connected();
    }

    // ---- outline ----

    private int[][] outline() {
        for (int i = 0; i < 40; i++) {
            int[][] c = switch (scheme) {
                case BASTIDE -> {
                    int half = 55 + rng.nextInt(8);
                    int other = Math.min(62, half + rng.nextInt(-4, 8));
                    yield box(half, half, other, other);
                }
                case HIGH_STREET -> rng.nextBoolean() ? box(68 + rng.nextInt(8), 68 + rng.nextInt(8), 40 + rng.nextInt(8), 40 + rng.nextInt(8))
                        : box(40 + rng.nextInt(8), 40 + rng.nextInt(8), 68 + rng.nextInt(8), 68 + rng.nextInt(8));
                case CROSSING -> box(48 + rng.nextInt(18), 48 + rng.nextInt(18), 48 + rng.nextInt(18), 48 + rng.nextInt(18));
                case ROUND -> {
                    int[] r = {60 + rng.nextInt(12), 60 + rng.nextInt(12), 60 + rng.nextInt(12), 60 + rng.nextInt(12)};
                    int[] n = new int[8];
                    for (int k = 0; k < 8; k++) {
                        n[k] = 21 + rng.nextInt(8);
                    }
                    yield notched(r, n, 0b1111);
                }
                case CORNERED -> {
                    int[] r = {52 + rng.nextInt(16), 52 + rng.nextInt(16), 52 + rng.nextInt(16), 52 + rng.nextInt(16)};
                    int[] n = new int[8];
                    for (int k = 0; k < 8; k++) {
                        n[k] = 28 + rng.nextInt(16);
                    }
                    yield notched(r, n, 1 << rng.nextInt(4));
                }
                case TWIN -> {
                    int[] r = {58 + rng.nextInt(14), 58 + rng.nextInt(14), 58 + rng.nextInt(14), 58 + rng.nextInt(14)};
                    int[] n = new int[8];
                    for (int k = 0; k < 8; k++) {
                        n[k] = 26 + rng.nextInt(16);
                    }
                    yield notched(r, n, rng.nextBoolean() ? 0b0101 : 0b1010);
                }
            };
            if (Arrays.stream(c).allMatch(p -> Math.hypot(Math.abs(p[0]) + 4, Math.abs(p[1]) + 4) <= FARTHEST)
                    && edges(c).stream().allMatch(e -> fits(e.to() - e.from() - 9))) {
                return c;
            }
        }
        return null;
    }

    private static int[][] box(int west, int east, int north, int south) {
        return new int[][] {{-west, -north}, {east, -north}, {east, south}, {-west, south}};
    }

    /**
     * A rectangle with steps cut out of its corners.
     *
     * @param r distance of the west, east, north and south wall
     * @param n width and depth of the step at each corner, clockwise from north-west
     * @param which corners to cut, bit 0 the north-west
     */
    private static int[][] notched(int[] r, int[] n, int which) {
        List<int[]> out = new ArrayList<>();
        int[][] c = box(r[0], r[1], r[2], r[3]);
        for (int i = 0; i < 4; i++) {
            int x = c[i][0];
            int z = c[i][1];
            if ((which >> i & 1) == 0) {
                out.add(c[i]);
                continue;
            }
            int ix = x - Integer.signum(x) * n[2 * i];
            int iz = z - Integer.signum(z) * n[2 * i + 1];
            if (i % 2 == 0) {
                out.addAll(List.of(new int[] {x, iz}, new int[] {ix, iz}, new int[] {ix, z}));
            } else {
                out.addAll(List.of(new int[] {ix, z}, new int[] {ix, iz}, new int[] {x, iz}));
            }
        }
        return out.toArray(int[][]::new);
    }

    /** Measures how deep inside the wall every column lies, as far as anybody asks. */
    private void survey() {
        int w = 2 * REACH + 1;
        for (int z = -95; z <= 95; z++) {
            for (int x = -95; x <= 95; x++) {
                depth[(z + REACH) * w + x + REACH] = (byte) (inside(x, z) ? 1 : 0);
            }
        }
        for (int k = 1; k < DEEP; k++) {
            for (int i = w + 1; i < depth.length - w - 1; i++) {
                if (depth[i] == k && depth[i - 1] >= k && depth[i + 1] >= k && depth[i - w] >= k && depth[i + w] >= k && depth[i - w - 1] >= k
                        && depth[i - w + 1] >= k && depth[i + w - 1] >= k && depth[i + w + 1] >= k) {
                    depth[i]++;
                }
            }
        }
    }

    /** Whether a column lies inside the wall and at least {@code by} from the middle of it. */
    private boolean within(int x, int z, int by) {
        return depth[(z + REACH) * (2 * REACH + 1) + x + REACH] > by;
    }

    private boolean inside(int x, int z) {
        boolean in = false;
        for (int i = 0; i < corners.length; i++) {
            int[] a = corners[i];
            int[] b = corners[(i + 1) % corners.length];
            if (a[0] == b[0] && x == a[0] && z >= Math.min(a[1], b[1]) && z <= Math.max(a[1], b[1])
                    || a[1] == b[1] && z == a[1] && x >= Math.min(a[0], b[0]) && x <= Math.max(a[0], b[0])) {
                return true;
            }
            if (a[0] == b[0] && a[0] > x && z >= Math.min(a[1], b[1]) && z < Math.max(a[1], b[1])) {
                in = !in;
            }
        }
        return in;
    }

    // ---- market and gates ----

    private int[] market() {
        return switch (scheme) {
            case BASTIDE -> {
                int half = 12 + rng.nextInt(4);
                yield new int[] {-half, -half, half, half};
            }
            case HIGH_STREET -> {
                int half = 8 + rng.nextInt(3);
                int a = 22 + rng.nextInt(12);
                int b = 22 + rng.nextInt(12);
                yield corners[1][0] - corners[0][0] > corners[2][1] - corners[1][1] ? new int[] {-a, -half, b, half} : new int[] {-half, -a, half, b};
            }
            default -> new int[] {-9 - rng.nextInt(10), -9 - rng.nextInt(10), 9 + rng.nextInt(10), 9 + rng.nextInt(10)};
        };
    }

    /** Picks the gates and leads a street from each to the square. */
    private Integer[] gates(List<Edge> edges) {
        Integer[] out = new Integer[edges.size()];
        boolean wide = corners[1][0] - corners[0][0] > corners[corners.length - 1][1] - corners[1][1];
        int sides = switch (scheme) {
            case BASTIDE, CROSSING -> 0b1111;
            case HIGH_STREET -> (wide ? 0b1010 : 0b0101) | (rng.nextInt(3) == 0 ? 1 << rng.nextInt(4) : 0);
            default -> rng.nextInt(3) == 0 ? 0b1111 : 0b1111 & ~(1 << rng.nextInt(4));
        };
        for (int s = 0; s < 4; s++) {
            if ((sides >> s & 1) == 0) {
                continue;
            }
            int side = s;
            // Only the outermost wall of a side can be reached from the road.
            Edge e = edges.stream().filter(q -> q.side() == side).max((p, q) -> Integer.compare(p.line(), q.line())).orElseThrow();
            int spread = switch (scheme) {
                case BASTIDE -> 1;
                case HIGH_STREET -> 6;
                case CROSSING -> 34;
                default -> 22;
            };
            Integer at = null;
            for (int i = 0; i < 60 && at == null; i++) {
                int c = rng.nextInt(-spread, spread + 1);
                if (gated(e, c) && (scheme != Scheme.CROSSING || Math.abs(c) > 7)) {
                    at = c;
                }
            }
            if (at == null) {
                return null;
            }
            out[edges.indexOf(e)] = at;
            List<int[]> way = way(s, at, e.line());
            if (way == null) {
                return null;
            }
            ways.add(new Way(s, at, way));
        }
        return out;
    }

    private List<int[]> way(int side, int at, int line) {
        int[] p = unspin(square[0], square[1], side);
        int[] q = unspin(square[2], square[3], side);
        int left = Math.min(p[0], q[0]);
        int right = Math.max(p[0], q[0]);
        int front = Math.max(p[1], q[1]);
        List<int[]> out = new ArrayList<>();
        out.add(spin(at, line + 8, side));
        if (at >= left + 3 && at <= right - 3) {
            out.add(spin(at, 0, side));
            return out;
        }
        int room = line - BLOCKS - 14 - (front + 16);
        if (room >= 0 && rng.nextInt(3) > 0) {
            // Once around a corner, half way in.
            int turn = front + 16 + rng.nextInt(room + 1);
            int aim = Math.clamp(at, left + 4, right - 4);
            out.add(spin(at, turn, side));
            out.add(spin(aim, turn, side));
            out.add(spin(aim, 0, side));
        } else {
            // Past the square and in from the side.
            int turn = front >= 9 ? rng.nextInt(0, front - 5) : 0;
            out.add(spin(at, turn, side));
            out.add(spin(0, turn, side));
        }
        return out;
    }

    // ---- landmarks ----

    private boolean landmarks() {
        List<String> kinds = new ArrayList<>(List.of(pick(List.of("town/church", "town/church_b", "town/church_c")),
                pick(List.of("town/guild_hall", "town/guild_hall_m", "town/guild_hall_b", "town/guild_hall_b_m")),
                pick(List.of("town/inn", "town/inn_m", "town/inn_b", "town/inn_b_m"))));
        Collections.shuffle(kinds, new Random(rng.nextLong()));
        for (String k : kinds) {
            if (!site(kit.get(k), Ground.PLAZA, palette.landmark()) && !site(kit.get(k), Ground.HIGHWAY, palette.landmark())) {
                return false;
            }
        }
        return site(kit.get(pick(List.of("town/smithy", "town/smithy_m"))), Ground.HIGHWAY, palette.house(rng));
    }

    /** Finds a landmark a place with its whole front on a street or square. */
    private boolean site(Blueprint b, Ground street, Look look) {
        List<int[]> fit = new ArrayList<>();
        for (int side = 0; side < 4; side++) {
            for (int front = -80; front <= 80; front++) {
                for (int a = -80; a <= 80; a++) {
                    if (fronts(b, a, front, side, street, true)) {
                        fit.add(new int[] {a, front, side});
                    }
                }
            }
        }
        if (fit.isEmpty()) {
            return false;
        }
        int[] f = fit.get(rng.nextInt(fit.size()));
        block(b, f[0], f[1], f[2], look);
        if (b.function().equals("church")) {
            // People linger between its buttresses, so nobody may build right against it.
            Plot p = plots.getLast();
            pave(p.x() - 1, p.z() - 1, p.x() + b.sizeX(p.turns()), p.z() + b.sizeZ(p.turns()), Ground.VERGE);
        }
        return true;
    }

    /** Whether a building fits with its front row right on a street. */
    private boolean fronts(Blueprint b, int a, int front, int side, Ground street, boolean exact) {
        int[] l = spin(a, front + 1, side);
        int[] r = spin(a + b.width() - 1, front + 1, side);
        if (exact ? at(l[0], l[1]) != street || at(r[0], r[1]) != street : !at(l[0], l[1]).isRoad() || !at(r[0], r[1]).isRoad()) {
            return false;
        }
        int[] c = spin(a, front, side);
        if (at(c[0], c[1]) != Ground.WILD) {
            return false;
        }
        for (int i = 1; i < b.width() - 1; i++) {
            int[] m = spin(a + i, front + 1, side);
            if (!at(m[0], m[1]).isRoad()) {
                return false;
            }
        }
        int[] p = spin(a, front - b.depth() + 1, side);
        int[] q = spin(a + b.width() - 1, front, side);
        return all(p[0], p[1], q[0], q[1], Ground.WILD) && within(p[0], p[1], BLOCKS) && within(q[0], q[1], BLOCKS)
                && within(p[0], q[1], BLOCKS) && within(q[0], p[1], BLOCKS);
    }

    // ---- lanes ----

    /** Cuts lanes until no block is too deep for houses on both sides and a yard between. */
    private void lanes() {
        int longest = scheme == Scheme.BASTIDE ? 44 : 38 + rng.nextInt(18);
        List<List<int[]>> todo = new ArrayList<>(blocks());
        for (int cuts = 0; !todo.isEmpty() && cuts < 40;) {
            List<int[]> block = todo.removeLast();
            int[] lo = {1000, 1000};
            int[] hi = {-1000, -1000};
            for (int[] c : block) {
                for (int k = 0; k < 2; k++) {
                    lo[k] = Math.min(lo[k], c[k]);
                    hi[k] = Math.max(hi[k], c[k]);
                }
            }
            int w = hi[0] - lo[0] + 1;
            int d = hi[1] - lo[1] + 1;
            if (Math.max(w, d) <= longest && Math.min(w, d) <= 36) {
                continue;
            }
            int axis = w >= d ? 0 : 1;
            cuts++;
            if (!cut(block, axis, lo, hi) && !cut(block, 1 - axis, lo, hi)) {
                continue;
            }
            todo = new ArrayList<>(blocks());
        }
    }

    /** Connected pieces of land nobody has built on. */
    private List<List<int[]>> blocks() {
        List<List<int[]>> out = new ArrayList<>();
        boolean[] seen = new boolean[(2 * REACH + 1) * (2 * REACH + 1)];
        for (int z0 = -90; z0 <= 90; z0++) {
            for (int x0 = -90; x0 <= 90; x0++) {
                if (!ground(x0, z0, seen)) {
                    continue;
                }
                List<int[]> block = new ArrayList<>();
                ArrayDeque<int[]> queue = new ArrayDeque<>(List.of(new int[] {x0, z0}));
                while (!queue.isEmpty()) {
                    int[] c = queue.poll();
                    block.add(c);
                    for (int s = 0; s < 4; s++) {
                        int x = c[0] + SiteFrame.DX[s];
                        int z = c[1] + SiteFrame.DZ[s];
                        if (ground(x, z, seen)) {
                            queue.add(new int[] {x, z});
                        }
                    }
                }
                if (block.size() > 500) {
                    out.add(block);
                }
            }
        }
        return out;
    }

    private boolean ground(int x, int z, boolean[] seen) {
        int k = (z + REACH) * (2 * REACH + 1) + x + REACH;
        if (seen[k] || at(x, z) != Ground.WILD || !within(x, z, BLOCKS)) {
            return false;
        }
        seen[k] = true;
        return true;
    }

    /** Lays a lane across a block, at right angles to {@code axis}. Unless the town was planned, it may bend on the way. */
    private boolean cut(List<int[]> block, int axis, int[] lo, int[] hi) {
        int length = hi[axis] - lo[axis] + 1;
        Map<Integer, List<Integer>> rows = new HashMap<>();
        for (int[] c : block) {
            rows.computeIfAbsent(c[axis], k -> new ArrayList<>()).add(c[1 - axis]);
        }
        int half = rng.nextInt(3) == 0 ? 2 : 1;
        if (length < 25 + 2 * half) {
            return false;
        }
        for (int i = 0; i < 30; i++) {
            int middle = (lo[axis] + hi[axis]) / 2;
            int loose = scheme == Scheme.BASTIDE ? i / 3 : Math.max(1, (length - 26) / 2);
            int c = Math.clamp(middle + rng.nextInt(-loose, loose + 1), lo[axis] + 12 + half, hi[axis] - 12 - half);
            int bend = scheme == Scheme.BASTIDE || rng.nextInt(2) == 0 ? 0 : rng.nextInt(3, 7) * (rng.nextBoolean() ? 1 : -1);
            if (c + bend < lo[axis] + 12 + half || c + bend > hi[axis] - 12 - half) {
                bend = 0;
            }
            int[] ends = ends(rows.getOrDefault(c, List.of()));
            int[] others = ends(rows.getOrDefault(c + bend, List.of()));
            if (ends == null || others == null || bend != 0 && (ends[0] != others[0] || ends[1] != others[1])) {
                continue;
            }
            int turn = (ends[0] + ends[1]) / 2;
            // At least one end has to meet a street.
            if (!road(axis, c, ends[0] - 1) && !road(axis, c + bend, ends[1] + 1)) {
                continue;
            }
            Ground g = half == 2 ? Ground.ROAD : Ground.TRACK;
            lane(axis, c - half, ends[0], c + half, bend == 0 ? ends[1] : turn, g);
            if (bend != 0) {
                lane(axis, Math.min(c, c + bend) - half, turn - half, Math.max(c, c + bend) + half, turn + half, g);
                lane(axis, c + bend - half, turn, c + bend + half, ends[1], g);
            }
            return true;
        }
        return false;
    }

    private static int[] ends(List<Integer> row) {
        if (row.isEmpty()) {
            return null;
        }
        int lo = Collections.min(row);
        int hi = Collections.max(row);
        return hi - lo + 1 == row.size() ? new int[] {lo, hi} : null;
    }

    private boolean road(int axis, int along, int across) {
        return (axis == 0 ? at(along, across) : at(across, along)).isRoad();
    }

    private void lane(int axis, int a0, int c0, int a1, int c1, Ground g) {
        if (axis == 0) {
            pave(a0, c0, a1, c1, g);
        } else {
            pave(c0, a0, c1, a1, g);
        }
    }

    // ---- houses ----

    private void fill() {
        for (Ground street : new Ground[] {Ground.PLAZA, Ground.HIGHWAY, Ground.ROAD, Ground.TRACK}) {
            List<Integer> sides = new ArrayList<>(List.of(0, 1, 2, 3));
            Collections.shuffle(sides, new Random(rng.nextLong()));
            for (int side : sides) {
                for (int front = -84; front <= 84; front++) {
                    row(street, side, front);
                }
            }
        }
    }

    private void row(Ground street, int side, int front) {
        String last = "";
        for (int a = -84; a <= 84;) {
            int[] c = spin(a, front, side);
            int[] o = spin(a, front + 1, side);
            if (at(c[0], c[1]) != Ground.WILD || at(o[0], o[1]) != street) {
                a++;
                continue;
            }
            if (street != Ground.PLAZA && rng.nextInt(100) < airy) {
                a += 5 + rng.nextInt(5);
                continue;
            }
            String placed = null;
            for (int i = 0; i < 9 && placed == null; i++) {
                String name = i < 7 ? choose(street) : "town/" + SMALL.get(i - 7 == 0 ? 0 : 2);
                if (!name.equals(last) && fronts(kit.get(name), a, front, side, street, false)) {
                    placed = name;
                }
            }
            if (placed == null) {
                a++;
                continue;
            }
            block(kit.get(placed), a, front, side, palette.house(rng));
            houses++;
            last = placed;
            a += kit.get(placed).width() + (rng.nextInt(4) == 0 ? 2 : 0);
        }
    }

    private String choose(Ground street) {
        if (street == Ground.TRACK && scheme != Scheme.BASTIDE && airy > 14 && rng.nextInt(2) == 0) {
            return pick(RURAL);
        }
        if (rng.nextInt(3) == 0) {
            return "town/" + pick(manner);
        }
        return "town/" + pick(street == Ground.PLAZA || street == Ground.HIGHWAY ? RICH : street == Ground.ROAD ? COMMON : POOR);
    }

    // ---- what makes a place of it ----

    private void centre() {
        Blueprint b = kit.get(pick(List.of("village/well", "town/fountain", "town/market_cross", "town/statue", "town/old_tree", "town/pavilion")));
        put(b, -(b.width() / 2), -(b.depth() / 2), 0, palette.landmark());
        int stalls = 4 + rng.nextInt(4);
        for (int i = 0; i < 300 && stalls > 0; i++) {
            Blueprint s = kit.get(rng.nextBoolean() ? "village/stall_a" : "village/stall_b");
            int turns = rng.nextInt(4);
            int x = rng.nextInt(Math.max(square[0], -20), Math.min(square[2], 20));
            int z = rng.nextInt(Math.max(square[1], -20), Math.min(square[3], 20));
            if (Math.hypot(x + 2, z + 2) > 5 && level(x - 1, z - 1, x + s.sizeX(turns), z + s.sizeZ(turns))) {
                put(s, x, z, turns, palette.house(rng));
                stalls--;
            }
        }
    }

    private boolean level(int x0, int z0, int x1, int z1) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                if (at(x, z) != Ground.PLAZA || x < square[0] + 2 || x > square[2] - 2 || z < square[1] + 2 || z > square[3] - 2) {
                    return false;
                }
            }
        }
        return true;
    }

    private void yards() {
        Plot church = plots.stream().filter(p -> p.blueprint().function().equals("church")).findFirst().orElseThrow();
        for (int i = 0; i < 400; i++) {
            if (yard("town/yard_graves", church.x() + rng.nextInt(-9, 24), church.z() + rng.nextInt(-9, 24))) {
                break;
            }
        }
        List<String> kinds = List.of("town/yard_beds", "town/yard_beds", "town/yard_tree", "town/yard_tree", "town/yard_wood", "town/yard_goods", "town/yard_wash");
        for (int i = 0; i < 5000; i++) {
            yard(pick(kinds), rng.nextInt(-84, 85), rng.nextInt(-84, 85));
        }
    }

    private boolean yard(String name, int x, int z) {
        Blueprint b = kit.get(name);
        int turns = rng.nextInt(4);
        int mx = x + b.sizeX(turns);
        int mz = z + b.sizeZ(turns);
        if (!within(x, z, BLOCKS) || !within(mx, mz, BLOCKS) || !within(x, mz, BLOCKS) || !within(mx, z, BLOCKS) || !all(x - 1, z - 1, mx, mz, Ground.WILD)) {
            return false;
        }
        put(b, x, z, turns, palette.base());
        return true;
    }

    /** Lamps and flower tubs at the edge of the main streets, out of the way of doors. */
    private void furnish() {
        int every = 9 + rng.nextInt(6);
        List<int[]> put = new ArrayList<>();
        for (int z = -84; z <= 84; z++) {
            for (int x = -84; x <= 84; x++) {
                Ground g = at(x, z);
                if (g != Ground.HIGHWAY && g != Ground.PLAZA || !within(x, z, BLOCKS + 3)) {
                    continue;
                }
                int sx = x;
                int sz = z;
                boolean edge = false;
                for (int s = 0; s < 4; s++) {
                    Ground n = at(x + SiteFrame.DX[s], z + SiteFrame.DZ[s]);
                    edge |= n == Ground.BUILDING || n == Ground.VERGE;
                }
                if (edge && rng.nextInt(3) == 0 && put.stream().allMatch(p -> Math.abs(p[0] - sx) + Math.abs(p[1] - sz) >= every)
                        && plots.stream().allMatch(p -> Math.abs(p.doorX() - sx) + Math.abs(p.doorZ() - sz) > 3)) {
                    put.add(new int[] {x, z});
                }
            }
        }
        for (int[] p : put) {
            put(kit.get(g(p) && rng.nextInt(3) == 0 ? "town/tub" : "town/lamp"), p[0], p[1], 0, palette.base());
        }
    }

    private boolean g(int[] p) {
        return at(p[0], p[1]) == Ground.PLAZA;
    }

    private <T> T pick(List<T> from) {
        return from.get(rng.nextInt(from.size()));
    }
}
