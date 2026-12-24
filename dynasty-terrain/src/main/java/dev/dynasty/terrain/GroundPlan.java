package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * A walled place as it is drawn up, before it is put on the map: coordinates count from its centre, x to the east and z
 * to the south. Roads are led to its gates, so it is finished before the roads are.
 *
 * <p>Sides are numbered as everywhere, clockwise from south. Along a side, positions run left to right as seen from
 * outside, and depth counts outwards from the centre; {@link #spin} turns such a pair into x and z.
 */
class GroundPlan {
    /** From the middle of a corner tower and of a gatehouse to their edges. */
    int tower = 4;
    int gate = 7;

    /**
     * One building.
     *
     * @param blueprint template
     * @param x lowest x once turned
     * @param z lowest z once turned
     * @param turns clockwise quarter turns
     * @param look what it is made of
     */
    record Plot(Blueprint blueprint, int x, int z, int turns, Look look) {
        int doorX() {
            return x + blueprint.turnedX(blueprint.door(), blueprint.depth(), turns);
        }

        int doorZ() {
            return z + blueprint.turnedZ(blueprint.door(), blueprint.depth(), turns);
        }
    }

    /**
     * A gate and the street behind it.
     *
     * @param side which way it looks
     * @param along where on that side
     * @param street from just outside the gate to the last corner before the centre
     */
    record Way(int side, int along, List<int[]> street) {
    }

    /** One straight stretch of wall between two corners. */
    record Edge(int side, int line, int from, int to) {
    }

    final int reach;
    final byte[] cover;
    final List<Plot> plots = new ArrayList<>();
    final List<Way> ways = new ArrayList<>();
    /** Level ground kept free for whoever rules here to build on. */
    final List<SitePlan.Lot> lots = new ArrayList<>();
    final Blueprints kit;
    final SplittableRandom rng;
    final Looks.Palette palette;
    /** Radius of the road that skirts it; 0 for the usual one. */
    int ring;
    /** The wall's corners, clockwise. */
    int[][] corners;
    /** First and last column of a moat, counted from the middle of the wall. */
    static final int MOAT_FROM = 7;
    static final int MOAT_TO = 11;
    private static final int DEEP = 13;
    private final byte[] depth;

    GroundPlan(int reach, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        this.reach = reach;
        this.kit = kit;
        this.rng = rng;
        this.palette = palette;
        cover = new byte[(2 * reach + 1) * (2 * reach + 1)];
        depth = new byte[cover.length];
    }

    // ---- walls ----

    /** The corners of a wall, clockwise as seen on a map. */
    static List<Edge> edges(int[][] corners) {
        List<Edge> out = new ArrayList<>();
        for (int i = 0; i < corners.length; i++) {
            int[] a = corners[i];
            int[] b = corners[(i + 1) % corners.length];
            // Clockwise with z to the south: the wall that runs east looks north.
            int side = b[0] > a[0] ? 2 : b[0] < a[0] ? 0 : b[1] > a[1] ? 3 : 1;
            int[] p = unspin(a[0], a[1], side);
            int[] q = unspin(b[0], b[1], side);
            out.add(new Edge(side, p[1], Math.min(p[0], q[0]), Math.max(p[0], q[0])));
        }
        return out;
    }

    /** Whether walls of a length can be made up of whole pieces. */
    static boolean fits(int n) {
        return n == 0 || n == 4 || n == 5 || n >= 8 && n <= 10 || n >= 12;
    }

    /** Whether a gate can stand at a place on a wall. */
    final boolean gated(Edge e, int at) {
        int left = at - gate - (e.from + tower + 1);
        int right = e.to - tower - 1 - (at + gate);
        return left >= 0 && right >= 0 && fits(left) && fits(right);
    }

    /**
     * Walls all round.
     *
     * @param set folder of the pieces, {@code town} or {@code castle}
     * @param gates where the gate of an edge stands, {@code null} for none
     * @param murals towers between the corners, {@code null} for none
     */
    void walls(String set, int[][] corners, List<Edge> edges, Integer[] gates, String tower, String murals) {
        walls(set, set + "/gatehouse", corners, edges, gates, tower, murals);
    }

    /** The same with a gatehouse of another kind. */
    final void walls(String set, String gatehouse, int[][] corners, List<Edge> edges, Integer[] gates, String cornerTower, String murals) {
        Look look = palette.base();
        for (int i = 0; i < corners.length; i++) {
            boolean[] open = new boolean[4];
            open[direction(corners[i], corners[(i + corners.length - 1) % corners.length])] = true;
            open[direction(corners[i], corners[(i + 1) % corners.length])] = true;
            // Unturned, a corner tower opens to the west and the north.
            int turns = 0;
            while (!open[1 + turns & 3] || !open[2 + turns & 3]) {
                turns++;
            }
            Blueprint b = kit.get(cornerTower);
            put(b, corners[i][0] - b.width() / 2, corners[i][1] - b.depth() / 2, turns, look);
        }
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            int from = e.from + tower + 1;
            int to = e.to - tower - 1;
            if (gates[i] != null) {
                along(kit.get(gatehouse), gates[i] - gate, e, look);
                stretch(set, e, from, gates[i] - gate - from, murals, look);
                stretch(set, e, gates[i] + gate + 1, to - gates[i] - gate, murals, look);
            } else {
                stretch(set, e, from, to - from + 1, murals, look);
            }
        }
    }

    private static int direction(int[] from, int[] to) {
        return to[1] > from[1] ? 0 : to[0] < from[0] ? 1 : to[1] < from[1] ? 2 : 3;
    }

    private void stretch(String set, Edge e, int from, int n, String murals, Look look) {
        if (murals != null && n >= 34) {
            Blueprint mural = kit.get(murals);
            int left = (n - mural.width()) / 2;
            for (int k = 0; k < 12; k++) {
                int t = left + rng.nextInt(-5, 6);
                if (fits(t) && fits(n - mural.width() - t)) {
                    left = t;
                    break;
                }
            }
            if (fits(left) && fits(n - mural.width() - left)) {
                stretch(set, e, from, left, murals, look);
                along(mural, from + left, e, look);
                stretch(set, e, from + left + mural.width(), n - mural.width() - left, murals, look);
                return;
            }
        }
        int fours = 0;
        while ((n - 4 * fours) % 5 != 0) {
            fours++;
        }
        for (int at = from; at < from + n; fours--) {
            Blueprint b = kit.get(set + (fours > 0 ? "/wall_4" : "/wall"));
            along(b, at, e, look);
            at += b.width();
        }
    }

    /** Places a piece whose outer face looks out of the wall. */
    private void along(Blueprint b, int at, Edge e, Look look) {
        int front = e.line + 2 + (b.depth() - 5) / 2;
        block(b, at, front, e.side, look);
    }

    // ---- inside and outside ----

    /** Measures how deep inside the wall every column lies, as far as anybody asks. */
    final void survey() {
        int w = 2 * reach + 1;
        int far = Math.min(95, reach - 2);
        for (int z = -far; z <= far; z++) {
            for (int x = -far; x <= far; x++) {
                depth[(z + reach) * w + x + reach] = (byte) (inside(x, z) ? 1 : 0);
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
    final boolean within(int x, int z, int by) {
        if (Math.abs(x) > reach || Math.abs(z) > reach) {
            return false;
        }
        return depth[(z + reach) * (2 * reach + 1) + x + reach] > by;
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

    /** Digs a moat round the walls, except where a street goes out. */
    final void moat() {
        moat(MOAT_FROM, MOAT_TO);
    }

    /**
     * The same at another distance.
     *
     * @param first first column of water, counted from the middle of the wall
     * @param last last column of water
     */
    final void moat(int first, int last) {
        int w = 2 * reach + 1;
        byte[] near = new byte[w * w];
        for (int k = 1; k <= last; k++) {
            for (int z = -reach + 1; z < reach; z++) {
                for (int x = -reach + 1; x < reach; x++) {
                    int i = (z + reach) * w + x + reach;
                    if (near[i] != 0 || within(x, z, 0)) {
                        continue;
                    }
                    for (int n : new int[] {i - 1, i + 1, i - w, i + w, i - w - 1, i - w + 1, i + w - 1, i + w + 1}) {
                        if (k == 1 ? depth[n] > 0 : near[n] == k - 1) {
                            near[i] = (byte) k;
                            break;
                        }
                    }
                }
            }
        }
        for (int i = 0; i < near.length; i++) {
            int x = i % w - reach;
            int z = i / w - reach;
            if (near[i] >= first && at(x, z) == Ground.WILD) {
                set(x, z, Ground.MOAT);
            }
        }
    }

    // ---- buildings ----

    /** Places a building that looks towards a side: {@code at} is its left end, {@code front} the row its front stands in. */
    final Plot block(Blueprint b, int at, int front, int side, Look look) {
        int[] p = spin(at, front - b.depth() + 1, side);
        int[] q = spin(at + b.width() - 1, front, side);
        return put(b, Math.min(p[0], q[0]), Math.min(p[1], q[1]), side, look);
    }

    final Plot put(Blueprint b, int x, int z, int turns, Look look) {
        Plot p = new Plot(b, x, z, turns & 3, look);
        plots.add(p);
        boolean open = b.function().equals("gate");
        for (int dz = 0; dz < b.sizeZ(turns); dz++) {
            for (int dx = 0; dx < b.sizeX(turns); dx++) {
                if (!open || at(x + dx, z + dz) == Ground.WILD) {
                    set(x + dx, z + dz, Ground.BUILDING);
                }
            }
        }
        return p;
    }

    /** Whether everything between two corners is of a kind. */
    final boolean all(int x0, int z0, int x1, int z1, Ground kind) {
        for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
                if (at(x, z) != kind) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Paves a rectangle where nothing is built yet. */
    final void pave(int x0, int z0, int x1, int z1, Ground g) {
        for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
                Ground old = at(x, z);
                if (old == Ground.WILD || old == Ground.TRACK || g == Ground.HIGHWAY && old != Ground.PLAZA) {
                    set(x, z, g);
                }
            }
        }
    }

    /** Paves a street along corners, {@code half} blocks to either side of its middle. */
    final void street(List<int[]> corners, int half, Ground g) {
        for (int i = 1; i < corners.size(); i++) {
            int[] a = corners.get(i - 1);
            int[] b = corners.get(i);
            pave(Math.min(a[0], b[0]) - half, Math.min(a[1], b[1]) - half, Math.max(a[0], b[0]) + half, Math.max(a[1], b[1]) + half, g);
        }
    }

    /** Treads a path from a place to the nearest road, around whatever is built. */
    final void tread(int x0, int z0) {
        int w = 2 * reach + 1;
        int[] from = new int[w * w];
        java.util.ArrayDeque<Integer> todo = new java.util.ArrayDeque<>();
        int start = (z0 + reach) * w + x0 + reach;
        from[start] = -1;
        todo.add(start);
        while (!todo.isEmpty()) {
            int c = todo.poll();
            int x = c % w - reach;
            int z = c / w - reach;
            Ground g = at(x, z);
            if (g.isRoad() && g != Ground.TRACK) {
                for (int k = from[c]; k > 0; k = from[k]) {
                    set(k % w - reach, k / w - reach, Ground.TRACK);
                }
                return;
            }
            for (int s = 0; s < 4; s++) {
                int nx = x + SiteFrame.DX[s];
                int nz = z + SiteFrame.DZ[s];
                int k = (nz + reach) * w + nx + reach;
                if (Math.max(Math.abs(nx), Math.abs(nz)) < reach && from[k] == 0 && at(nx, nz) != Ground.BUILDING
                        && lots.stream().noneMatch(l -> l.holds(nx, nz))) {
                    from[k] = c;
                    todo.add(k);
                }
            }
        }
    }

    /** Where one can walk from the centre without going through a building. */
    final Set<Integer> walk() {
        int w = 2 * reach + 1;
        Set<Integer> seen = new HashSet<>();
        List<Integer> todo = new ArrayList<>();
        for (int r = 0; r < 10 && todo.isEmpty(); r++) {
            for (int[] d : new int[][] {{r, 0}, {-r, 0}, {0, r}, {0, -r}}) {
                if (at(d[0], d[1]).isRoad() && seen.add((d[1] + reach) * w + d[0] + reach)) {
                    todo.add((d[1] + reach) * w + d[0] + reach);
                }
            }
        }
        while (!todo.isEmpty()) {
            int c = todo.removeLast();
            int x = c % w - reach;
            int z = c / w - reach;
            for (int s = 0; s < 4; s++) {
                int nx = x + SiteFrame.DX[s];
                int nz = z + SiteFrame.DZ[s];
                int k = (nz + reach) * w + nx + reach;
                if (Math.max(Math.abs(nx), Math.abs(nz)) < reach && at(nx, nz) != Ground.BUILDING && at(nx, nz) != Ground.WILD && seen.add(k)) {
                    todo.add(k);
                }
            }
        }
        return seen;
    }

    /** Whether every front door and every gate can be reached from the centre. */
    final boolean connected() {
        Set<Integer> walk = walk();
        int w = 2 * reach + 1;
        for (Plot p : plots) {
            String f = p.blueprint.function();
            boolean entered = !List.of("wall", "tower", "gate", "yard", "street", "green", "well", "market").contains(f);
            if (entered && !walk.contains((p.doorZ() + reach) * w + p.doorX() + reach)) {
                return false;
            }
        }
        for (Way way : ways) {
            int[] out = way.street.getFirst();
            if (!walk.contains((out[1] + reach) * w + out[0] + reach)) {
                return false;
            }
        }
        return true;
    }

    // ---- geometry ----

    /** Turns a position along a side and its depth into x and z. */
    static int[] spin(int along, int depth, int side) {
        return switch (side & 3) {
            case 0 -> new int[] {along, depth};
            case 1 -> new int[] {-depth, along};
            case 2 -> new int[] {-along, -depth};
            default -> new int[] {depth, -along};
        };
    }

    /** The reverse of {@link #spin}. */
    static int[] unspin(int x, int z, int side) {
        return switch (side & 3) {
            case 0 -> new int[] {x, z};
            case 1 -> new int[] {z, -x};
            case 2 -> new int[] {-x, -z};
            default -> new int[] {-z, x};
        };
    }

    final Ground at(int x, int z) {
        return Math.max(Math.abs(x), Math.abs(z)) > reach ? Ground.WILD : Ground.of(cover[(z + reach) * (2 * reach + 1) + x + reach]);
    }

    final void set(int x, int z, Ground g) {
        if (Math.max(Math.abs(x), Math.abs(z)) <= reach) {
            cover[(z + reach) * (2 * reach + 1) + x + reach] = (byte) g.ordinal();
        }
    }
}
