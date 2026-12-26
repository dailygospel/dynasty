package dev.dynasty.terrain;

import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Digs what lies under a settlement once everything above it stands. A village or a town has a gaol, a turret with a stair
 * down to two cells. A castle has stores, a kitchen, beds for those who work there, a strongroom and a prison under its
 * bailey, a stair that leads down to them from the court, and a drain that comes up among boulders outside the walls and
 * that nobody talks about.
 *
 * <p>Nothing above moves for it and no luck is drawn, so land that was planned before there were such things gets the same
 * as new land, wherever there is still room.
 */
final class Undercroft {
    /** From the ground plane down to where people stand; see {@code tools/structures/ostrane_under.py}. */
    private static final int DOWN = 11;
    /** Half of a turret, and half of the great vault under a castle. */
    private static final int TURRET = 2;
    private static final int VAULT = 14;
    /** How far below the rest the land may lie before a passage would come to light. */
    private static final int COVER = 5;
    /** How much deeper or higher than the castle the drain may come out. */
    private static final int DIP = 4;
    private static final int RISE = 8;
    /** How far a turret keeps from every door, and how far its own door may be from a path. */
    private static final int DOORS = 4;
    /** Guards stand on both sides of a gate, and carts pass between them. */
    private static final int GATES = 8;
    /** How far from the walls, and from the water before them, boulders may lie. */
    private static final int AFIELD = 14;
    private static final int PATH = 9;
    /** Lights along a passage. */
    private static final int LIGHTS = 9;
    /** What a corner costs a digger, in blocks. */
    private static final int CORNER = 6;

    private static final Set<String> WALLS = Set.of("wall", "tower", "gate");

    private final SiteFrame frame;
    private final Blueprints kit;
    private final SitePlanner.Lie lie;
    private final SitePlan plan;
    private final Look look;
    private final List<SitePlan.Piece> out = new ArrayList<>();
    /** Where a passage may not go, a square of {@link #wide} columns around the middle. */
    private final boolean[] taken;
    private final int wide;

    private Undercroft(SiteFrame frame, Blueprints kit, SitePlanner.Lie lie, SitePlan plan) {
        this.frame = frame;
        this.kit = kit;
        this.lie = lie;
        this.plan = plan;
        look = plan.look();
        wide = 2 * plan.reach() + 1;
        taken = new boolean[wide * wide];
    }

    /**
     * @param frame ground and position of the settlement
     * @param kit templates
     * @param lie the land
     * @param plan what stands above
     * @return what lies below, in the order in which it is built; nothing under a ruin, or where there is no room for a stair
     */
    static List<SitePlan.Piece> dig(SiteFrame frame, Blueprints kit, SitePlanner.Lie lie, SitePlan plan) {
        if (plan.info().ruined()) {
            return List.of();
        }
        Undercroft u = new Undercroft(frame, kit, lie, plan);
        if (u.isCastle()) {
            u.castle();
        } else {
            u.gaol();
        }
        return List.copyOf(u.out);
    }

    // ---- villages and towns

    private void gaol() {
        Blueprint b = kit.get("gaol");
        // The turret stands in the middle of the template's northern edge.
        int side = b.width() / 2;
        int[] best = null;
        double least = Double.MAX_VALUE;
        for (int turns = 0; turns < 4; turns++) {
            for (int z = -frame.plateau(); z <= frame.plateau(); z++) {
                for (int x = -frame.plateau(); x <= frame.plateau(); x++) {
                    double cost = Math.hypot(x, z);
                    // Not on the green, but not at the end of the world either.
                    cost = cost < 14 ? 60 - cost : cost;
                    if (cost < least && turret(x, z, turns)) {
                        int[] low = corner(b, x, z, side, TURRET, turns);
                        if (solid(low[0], low[1], low[0] + b.sizeX(turns) - 1, low[1] + b.sizeZ(turns) - 1)) {
                            least = cost;
                            best = new int[] {low[0], low[1], turns};
                        }
                    }
                }
            }
        }
        if (best != null) {
            put(b, best[0], best[1], 0, best[2]);
        }
    }

    // ---- castles

    private void castle() {
        if (!solid(-VAULT - 1, -VAULT - 1, VAULT + 1, VAULT + 1)) {
            return;
        }
        int[] stair = null;
        List<int[]> way = null;
        for (int[] at : courtyard()) {
            fill(false);
            block(0, 0, VAULT + 2);
            block(at[0], at[1], TURRET + 2);
            way = tunnel(at[0], at[1], at[2], 2);
            // The last tread lies in a corner, so there is also a way out to either side of the door.
            int[] left = GroundPlan.spin(0, 1, at[2]);
            for (int s = 1; s < 4 && way == null; s += 2) {
                fill(false);
                block(0, 0, VAULT + 2);
                block(at[0], at[1], TURRET + 2);
                way = tunnel(at[0] + left[0], at[1] + left[1], at[2] + s, 2);
            }
            if (way != null) {
                stair = at;
                break;
            }
        }
        if (stair == null) {
            return;
        }
        put(kit.get("castle/undercroft"), -VAULT, -VAULT, 0, 0);
        List<int[]> first = way;
        int[] mouth = null;
        List<int[]> drain = null;
        for (int[] at : outside()) {
            fill(false);
            block(0, 0, VAULT + 2);
            block(stair[0], stair[1], TURRET + 2);
            first.forEach(q -> block(q[0], q[1], 4));
            block(at[0], at[1], TURRET + 1);
            drain = tunnel(at[0], at[1], at[2], 1);
            if (drain != null) {
                mouth = at;
                break;
            }
        }
        if (mouth != null) {
            drain(mouth, drain);
        }
        Blueprint shell = kit.get("castle/passage_shell");
        Blueprint bore = kit.get("castle/passage_bore");
        spaced(first, 4).forEach(q -> put(shell, q[0] - 2, q[1] - 2, 0, 0));
        put(kit.get("castle/cellar_stair"), stair[0] - TURRET, stair[1] - TURRET, 0, stair[2]);
        // One narrow door through the wall of the turret, and from there on as wide as the galleries.
        int[] foot = first.getFirst();
        int[] then = first.get(1);
        put(kit.get("castle/passage_door"), 2 * foot[0] - then[0], 2 * foot[1] - then[1], 0, 0);
        spaced(first.subList(1, first.size()), 3).forEach(q -> put(bore, q[0] - 1, q[1] - 1, 0, 0));
        breach(first, bore, 1);
        lights(first, "castle/passage_light");
    }

    private void drain(int[] mouth, List<int[]> way) {
        Blueprint shell = kit.get("castle/drain_shell");
        Blueprint bore = kit.get("castle/drain_bore");
        spaced(way, 2).forEach(q -> put(shell, q[0] - 1, q[1] - 1, 0, 0));
        put(kit.get("castle/drain_foot"), mouth[0] - 2, mouth[1] - 2, 0, mouth[2]);
        int rise = mouth[3] - frame.groundY();
        // The foot is five layers high, and the boulders take the place of the topmost block.
        for (int layer = 5; layer < DOWN + rise; layer++) {
            put(kit.get("castle/drain_rung"), mouth[0] - 1, mouth[1] - 1, layer - DOWN, mouth[2]);
        }
        put(kit.get("castle/drain_mouth"), mouth[0] - 2, mouth[1] - 2, rise, mouth[2]);
        way.forEach(q -> put(bore, q[0], q[1], 0, 0));
        breach(way, bore, 0);
        lights(way, "castle/drain_light");
    }

    /** Breaks through the wall of the vault where a passage ends, which is straight before it. */
    private void breach(List<int[]> way, Blueprint bore, int half) {
        int[] end = way.getLast();
        int dx = Math.abs(end[0]) > Math.abs(end[1]) ? -Integer.signum(end[0]) : 0;
        int dz = dx == 0 ? -Integer.signum(end[1]) : 0;
        for (int i = 1; Math.max(Math.abs(end[0] + i * dx), Math.abs(end[1] + i * dz)) >= VAULT; i++) {
            put(bore, end[0] + i * dx - half, end[1] + i * dz - half, 0, 0);
        }
    }

    private void lights(List<int[]> way, String light) {
        for (int i = LIGHTS / 2; i < way.size(); i += LIGHTS) {
            put(kit.get(light), way.get(i)[0], way.get(i)[1], 0, 0);
        }
    }

    /** Every so manieth step of a way, and all of its corners and ends. */
    private static List<int[]> spaced(List<int[]> way, int apart) {
        List<int[]> some = new ArrayList<>();
        for (int i = 0; i < way.size(); i++) {
            boolean end = i == 0 || i == way.size() - 1;
            if (end || i % apart == 0 || way.get(i - 1)[0] != way.get(i + 1)[0] && way.get(i - 1)[1] != way.get(i + 1)[1]) {
                some.add(way.get(i));
            }
        }
        return some;
    }

    /** Where in the court a turret could stand, the best place first: x, z and which way its door looks. */
    private List<int[]> courtyard() {
        boolean[] walled = walled();
        List<int[]> found = new ArrayList<>();
        for (int turns = 0; turns < 4; turns++) {
            for (int z = -frame.ring(); z <= frame.ring(); z++) {
                for (int x = -frame.ring(); x <= frame.ring(); x++) {
                    // Clear of the vault, or the stair would come down in somebody's bed.
                    if (Math.max(Math.abs(x), Math.abs(z)) > VAULT + 4 && walled[cell(x, z)] && turret(x, z, turns)) {
                        found.add(new int[] {x, z, turns});
                    }
                }
            }
        }
        found.sort((a, b) -> Double.compare(Math.hypot(a[0], a[1]), Math.hypot(b[0], b[1])));
        return thin(found);
    }

    /** The columns one gets to from the middle without crossing a wall or a gate. */
    private boolean[] walled() {
        fill(false);
        for (SitePlan.Piece p : plan.pieces()) {
            if (WALLS.contains(p.blueprint().function())) {
                for (int z = p.z(); z <= p.maxZ(); z++) {
                    for (int x = p.x(); x <= p.maxX(); x++) {
                        if (in(x - frame.x(), z - frame.z())) {
                            taken[cell(x - frame.x(), z - frame.z())] = true;
                        }
                    }
                }
            }
        }
        boolean[] seen = new boolean[wide * wide];
        ArrayDeque<int[]> queue = new ArrayDeque<>(List.of(new int[] {0, 0}));
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            for (int s = 0; s < 4; s++) {
                int x = at[0] + SiteFrame.DX[s];
                int z = at[1] + SiteFrame.DZ[s];
                if (in(x, z) && !taken[cell(x, z)] && !seen[cell(x, z)]) {
                    seen[cell(x, z)] = true;
                    queue.add(new int[] {x, z});
                }
            }
        }
        return seen;
    }

    /** Where outside the walls boulders could lie: x, z, which way the drain leaves, and the ground plane there. */
    private List<int[]> outside() {
        boolean[] walled = walled();
        List<SitePlan.Piece> walls = plan.pieces().stream().filter(p -> WALLS.contains(p.blueprint().function())).toList();
        List<int[]> found = new ArrayList<>();
        int to = plan.reach() - 7;
        for (int z = -to; z <= to; z++) {
            for (int x = -to; x <= to; x++) {
                if (walled[cell(x, z)] || at(x, z) != Ground.WILD) {
                    continue;
                }
                int bx = x;
                int bz = z;
                if (walls.stream().anyMatch(p -> distance(p, bx, bz) < AFIELD)) {
                    continue;
                }
                int y = lie.ground(frame.x() + x, frame.z() + z);
                if (y < frame.groundY() - DIP || y > frame.groundY() + RISE || !wild(x, z, y)) {
                    continue;
                }
                // Out of the drain towards the castle.
                int turns = Math.abs(z) >= Math.abs(x) ? z < 0 ? 0 : 2 : x > 0 ? 1 : 3;
                found.add(new int[] {x, z, turns, y});
            }
        }
        // Not under the eyes of those at the gate, and as near to the walls as can be.
        found.sort((a, b) -> Double.compare(exposure(a), exposure(b)));
        return thin(found);
    }

    private double exposure(int[] at) {
        double gate = plan.pieces().stream().filter(p -> p.blueprint().function().equals("gate"))
                .mapToDouble(p -> Math.hypot(p.doorX() - frame.x() - at[0], p.doorZ() - frame.z() - at[1])).min().orElse(99);
        return Math.hypot(at[0], at[1]) + 2 * Math.max(0, 45 - gate);
    }

    /** The first of many and a few that lie well apart from it, in case nobody can dig there. */
    private static List<int[]> thin(List<int[]> all) {
        List<int[]> some = new ArrayList<>();
        for (int[] a : all) {
            if (some.size() < 12 && some.stream().allMatch(s -> Math.hypot(s[0] - a[0], s[1] - a[1]) > 6)) {
                some.add(a);
            }
        }
        return some;
    }

    // ---- room above

    /** Whether a turret could stand there, on grass nobody needs, with a path before its door. */
    private boolean turret(int x, int z, int turns) {
        for (int dz = -TURRET; dz <= TURRET; dz++) {
            for (int dx = -TURRET; dx <= TURRET; dx++) {
                if (!spare(x + dx, z + dz)) {
                    return false;
                }
            }
        }
        for (SitePlan.Piece p : plan.pieces()) {
            // Room to walk between it and the next house, and nothing right in front of anybody's door.
            int apart = p.blueprint().function().equals("gate") ? GATES : DOORS;
            if (distance(p, x, z) <= TURRET + 1 || Math.max(Math.abs(p.doorX() - frame.x() - x), Math.abs(p.doorZ() - frame.z() - z)) <= apart) {
                return false;
            }
        }
        for (int i = TURRET + 1; i <= TURRET + PATH; i++) {
            if (isCastle() && i > TURRET + 3) {
                // Within the walls everybody walks across the grass.
                return true;
            }
            int[] on = GroundPlan.spin(0, i, turns);
            Ground g = at(x + on[0], z + on[1]);
            if (g.isRoad()) {
                return true;
            }
            if (g != Ground.VERGE && g != Ground.WILD || uneven(x + on[0], z + on[1])) {
                return false;
            }
        }
        return false;
    }

    /** Blocks between a column and a building; 0 within it. */
    private int distance(SitePlan.Piece p, int x, int z) {
        int bx = frame.x() + x;
        int bz = frame.z() + z;
        return Math.max(Math.max(p.x() - bx, bx - p.maxX()), Math.max(0, Math.max(p.z() - bz, bz - p.maxZ())));
    }

    private boolean isCastle() {
        return plan.info().site().type() == SettlementType.CASTLE;
    }

    /** Whether a column is level grass, or the edge of a castle's court, on which no lord may build. */
    private boolean spare(int x, int z) {
        Ground g = at(x, z);
        return (g == Ground.VERGE || g == Ground.WILD || g == Ground.PLAZA && isCastle()) && !uneven(x, z) && lie.open(frame.x() + x, frame.z() + z)
                && plan.lots().stream().noneMatch(l -> l.holds(frame.x() + x, frame.z() + z));
    }

    /** Whether a column lies higher or lower than the settlement. */
    private boolean uneven(int x, int z) {
        return lie.ground(frame.x() + x, frame.z() + z) != frame.groundY();
    }

    /** Whether a heap of boulders five blocks wide would lie in nobody's way. */
    private boolean wild(int x, int z, int y) {
        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                int bx = frame.x() + x + dx;
                int bz = frame.z() + z + dz;
                if (at(x + dx, z + dz) != Ground.WILD || !lie.open(bx, bz) || Math.abs(lie.ground(bx, bz) - y) > 1) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Whether there is earth over the whole of a rectangle. */
    private boolean solid(int x0, int z0, int x1, int z1) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                if (lie.ground(frame.x() + x, frame.z() + z) < frame.groundY() - COVER) {
                    return false;
                }
            }
        }
        return true;
    }

    private Ground at(int x, int z) {
        return plan.coverAt(frame.x() + x, frame.z() + z);
    }

    // ---- digging

    private void fill(boolean with) {
        Arrays.fill(taken, with);
    }

    private void block(int x, int z, int half) {
        for (int dz = -half; dz <= half; dz++) {
            for (int dx = -half; dx <= half; dx++) {
                if (in(x + dx, z + dz)) {
                    taken[cell(x + dx, z + dz)] = true;
                }
            }
        }
    }

    private boolean in(int x, int z) {
        return Math.max(Math.abs(x), Math.abs(z)) < plan.reach() - 3;
    }

    private int cell(int x, int z) {
        return (z + plan.reach()) * wide + x + plan.reach();
    }

    /**
     * The shortest way with few corners from the foot of a stair to the middle of one side of the vault.
     *
     * @param half how far the passage reaches to both sides of its middle
     * @return the middle of the passage, step by step from the stair; null if there is none
     */
    private List<int[]> tunnel(int x, int z, int turns, int half) {
        int gone = TURRET + 2;
        int goal = VAULT + 2;
        int[] first = GroundPlan.spin(0, 1, turns);
        int[] cost = new int[wide * wide * 4];
        int[] from = new int[wide * wide * 4];
        Arrays.fill(cost, Integer.MAX_VALUE);
        PriorityQueue<int[]> queue = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
        // The first steps lead straight away from the stair and the last ones straight into the vault, whatever is said to be taken.
        ArrayDeque<int[]> open = new ArrayDeque<>();
        for (int i = TURRET + 1; i <= TURRET + 4; i++) {
            open.add(new int[] {x + first[0] * i, z + first[1] * i});
        }
        for (int s = 0; s < 4; s++) {
            for (int i = goal; i <= VAULT + 5; i++) {
                open.add(new int[] {SiteFrame.DX[s] * i, SiteFrame.DZ[s] * i});
            }
        }
        open.removeIf(q -> !in(q[0], q[1]));
        open.forEach(q -> taken[cell(q[0], q[1])] = false);
        int sx = x + first[0] * gone;
        int sz = z + first[1] * gone;
        // A stair that faces the vault from close by would lead into the wall of it.
        if (!in(sx, sz) || Math.max(Math.abs(sx), Math.abs(sz)) < VAULT + 1 + half) {
            return null;
        }
        int start = cell(sx, sz) * 4 + side(first[0], first[1]);
        cost[start] = 0;
        from[start] = -1;
        queue.add(new int[] {0, start});
        while (!queue.isEmpty()) {
            int[] next = queue.poll();
            int at = next[1];
            if (next[0] > cost[at]) {
                continue;
            }
            int cx = at / 4 % wide - plan.reach();
            int cz = at / 4 / wide - plan.reach();
            if (Math.min(Math.abs(cx), Math.abs(cz)) == 0 && Math.max(Math.abs(cx), Math.abs(cz)) == goal) {
                List<int[]> way = new ArrayList<>();
                for (int i = at; i >= 0; i = from[i]) {
                    way.add(new int[] {i / 4 % wide - plan.reach(), i / 4 / wide - plan.reach()});
                }
                // One step more at the beginning, up to the door of the stair.
                way.add(new int[] {sx - first[0], sz - first[1]});
                Collections.reverse(way);
                return way;
            }
            for (int s = 0; s < 4; s++) {
                int nx = cx + SiteFrame.DX[s];
                int nz = cz + SiteFrame.DZ[s];
                if ((s + 2 & 3) == (at & 3) || !in(nx, nz) || taken[cell(nx, nz)] || !solid(nx - half, nz - half, nx + half, nz + half)) {
                    continue;
                }
                int to = cell(nx, nz) * 4 + s;
                int c = next[0] + 1 + (s == (at & 3) ? 0 : CORNER);
                if (c < cost[to]) {
                    cost[to] = c;
                    from[to] = at;
                    queue.add(new int[] {c, to});
                }
            }
        }
        return null;
    }

    private static int side(int dx, int dz) {
        for (int s = 0; s < 4; s++) {
            if (SiteFrame.DX[s] == dx && SiteFrame.DZ[s] == dz) {
                return s;
            }
        }
        throw new IllegalArgumentException(dx + " " + dz);
    }

    // ---- putting up

    /** The low corner of a turned template whose column {@code ax, az} is to come to a place. */
    private static int[] corner(Blueprint b, int x, int z, int ax, int az, int turns) {
        return new int[] {x - b.turnedX(ax, az, turns), z - b.turnedZ(ax, az, turns)};
    }

    private void put(Blueprint b, int x, int z, int up, int turns) {
        out.add(new SitePlan.Piece(b, frame.x() + x, frame.z() + z, frame.groundY() + up, turns, look));
    }
}
