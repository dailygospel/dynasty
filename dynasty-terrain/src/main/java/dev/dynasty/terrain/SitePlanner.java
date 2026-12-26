package dev.dynasty.terrain;

import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Lays out a settlement. Villages gather along the roads that already cross there; castles are a square of curtain wall
 * around a bailey; towns follow the bastide plan of the river lands, a walled grid around an arcaded market square.
 */
final class SitePlanner {
    private static final int CASTLE_WALL = 27;
    private static final int TOWN_WALL = 62;
    /** Distance from a town's axis to its inner ring street. */
    private static final int RING_STREET = 38;
    /** Half of what stays free before and behind a gate, where carts pass. */
    private static final int PASSAGE = 2;
    /** How far before and behind a gate that is. */
    private static final int APPROACH = 26;
    /** A street is not wider than this, so what goes on for longer is its length. */
    private static final int WIDEST = 11;

    /** Which edition of the plans this land was laid out by, see {@link LandModel#LAYOUT}. */
    private final int layout;
    private final SiteFrame frame;
    private final Blueprints kit;
    private final RoadNetwork roads;
    private final Lie lie;
    private final SplittableRandom rng;
    private final int reach;
    private final byte[] cover;
    private final List<SitePlan.Piece> pieces = new ArrayList<>();
    private final List<SitePlan.Lot> lots = new ArrayList<>();
    private final List<SitePlan.Piece> misplaced = new ArrayList<>();

    /** The land as it is before settlements cover it. */
    interface Lie {
        /** Surface plane, with rivers, lakes, plateaus and roads in place. */
        int ground(int x, int z);

        /** Whether the column is dry and carries no road. */
        boolean open(int x, int z);

        /** Whether crops would grow here. */
        boolean fertile(int x, int z);
    }

    private SitePlanner(SiteFrame frame, Blueprints kit, RoadNetwork roads, Lie lie, RandomStreams streams, int layout) {
        this.layout = layout;
        this.frame = frame;
        this.kit = kit;
        this.roads = roads;
        this.lie = lie;
        this.rng = streams.stream("terrain/site", frame.info().site().id().value());
        this.reach = switch (frame.info().site().type()) {
            case TOWN -> 128;
            case CASTLE -> 84;
            case VILLAGE -> 92;
        };
        this.cover = new byte[(2 * reach + 1) * (2 * reach + 1)];
    }

    static SitePlan plan(SiteFrame frame, Blueprints kit, RoadNetwork roads, Lie lie, RandomStreams streams, int layout) {
        SitePlanner p = new SitePlanner(frame, kit, roads, lie, streams, layout);
        switch (frame.info().site().type()) {
            case TOWN -> {
                if (frame.drawn() == null) {
                    p.town();
                } else {
                    p.adopt(frame.drawn());
                    p.fields(4 + p.rng.nextInt(5), layout < 4 ? 106 : frame.plateau() + 2, layout < 4 ? 122 : frame.plateau() + 18);
                }
            }
            case CASTLE -> {
                if (frame.drawn() == null) {
                    p.castle();
                } else {
                    p.adopt(frame.drawn());
                    if (layout < 4 || frame.plateau() < 68) {
                        p.fields(2 + p.rng.nextInt(3), layout < 4 ? 62 : frame.plateau() + 3, 80);
                    }
                }
            }
            case VILLAGE -> {
                if (layout >= 3) {
                    p.hamlet();
                } else {
                    p.village();
                }
            }
        }
        if (layout >= 3) {
            p.lamps(streams.stream("terrain/lamps", frame.info().site().id().value()));
        }
        p.verges();
        SitePlan plan = new SitePlan(frame.info(), frame.palette().base(), p.pieces, p.reach, p.cover, p.lots, List.of(), p.misplaced);
        return plan.over(Undercroft.dig(frame, kit, lie, plan));
    }

    /** Takes over a place that was drawn up before the roads were. */
    private void adopt(GroundPlan plan) {
        if (plan.reach != reach) {
            throw new IllegalArgumentException("Drawn for " + plan.reach + ", not " + reach);
        }
        System.arraycopy(plan.cover, 0, cover, 0, cover.length);
        for (SitePlan.Lot l : plan.lots) {
            lots.add(new SitePlan.Lot(frame.x() + l.x(), frame.z() + l.z(), l.sizeX(), l.sizeZ()));
        }
        for (GroundPlan.Plot q : plan.plots) {
            pieces.add(new SitePlan.Piece(q.blueprint(), frame.x() + q.x(), frame.z() + q.z(), frame.groundY(), q.turns(), q.look()));
        }
    }

    // ---- village ----

    /** A village of the third edition: the same trades, but another green, other houses and other colours each time. */
    private void hamlet() {
        disc(0, 0, 6 + rng.nextInt(3), Ground.TRACK);
        String[] middle = {"village/well", "village/well", "town/old_tree", "town/market_cross", "town/pavilion"};
        Blueprint green = kit.get(middle[rng.nextInt(middle.length)]);
        put(green, -(green.width() / 2), -(green.depth() / 2), 0);
        List<String> wanted = new ArrayList<>(List.of("village/chapel", either("village/smithy"), either("village/longhouse"), either("village/barn")));
        int homes = 7 + rng.nextInt(6);
        int taste = rng.nextInt(2, 9);
        for (int i = 0; i < homes; i++) {
            wanted.add(either(rng.nextInt(10) < taste ? "village/cottage_a" : "village/cottage_b"));
        }
        List<String> more = new ArrayList<>(List.of(either("village/longhouse"), either("village/barn"), "village/windmill"));
        while (more.size() > 1 && rng.nextInt(3) == 0) {
            more.remove(rng.nextInt(more.size()));
        }
        wanted.addAll(more);
        for (String name : wanted) {
            settle(kit.get(name));
        }
        stalls(1 + rng.nextInt(3), 8);
        for (int i = 0, placed = 0; i < 500 && placed < 9; i++) {
            Blueprint b = kit.get(YARDS[rng.nextInt(YARDS.length)]);
            int turns = rng.nextInt(4);
            int x = rng.nextInt(-40, 41);
            int z = rng.nextInt(-40, 41);
            int mx = x + b.sizeX(turns) - 1;
            int mz = z + b.sizeZ(turns) - 1;
            if (inPlateau(x, z) && inPlateau(mx, mz) && inPlateau(x, mz) && inPlateau(mx, z) && beside(x - 3, z - 3, mx + 3, mz + 3) && wild(x - 1, z - 1, mx + 1, mz + 1)) {
                put(b, x, z, turns);
                placed++;
            }
        }
        fields(4 + rng.nextInt(5), 40, 86);
    }

    private static final String[] YARDS = {"town/yard_beds", "town/yard_beds", "town/yard_wood", "town/yard_wash", "town/yard_tree", "town/yard_goods"};

    private String either(String name) {
        return rng.nextBoolean() ? name : name + "_m";
    }

    /** Whether something is built within a rectangle. */
    private boolean beside(int x0, int z0, int x1, int z1) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                if (at(x, z) == Ground.BUILDING) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether nobody has built, trodden or ploughed anything within a rectangle, and no water stands there. */
    private boolean wild(int x0, int z0, int x1, int z1) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                if (at(x, z) != Ground.WILD || !open(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    private void village() {
        disc(0, 0, 7, Ground.TRACK);
        put("village/well", -2, -2, 0);
        List<String> wanted = new ArrayList<>(List.of("village/chapel", "village/smithy", "village/longhouse"));
        int homes = 8 + rng.nextInt(3);
        for (int i = 0; i < homes; i++) {
            wanted.add(rng.nextInt(5) < 3 ? "village/cottage_a" : "village/cottage_b");
        }
        wanted.add("village/barn");
        wanted.add("village/longhouse");
        wanted.add("village/barn");
        wanted.add("village/windmill");
        for (String name : wanted) {
            settle(kit.get(name));
        }
        stalls(2, 8);
        fields(5 + rng.nextInt(3), 40, 86);
    }

    /** Finds a plot for a building near the road, facing it, as close to the green as space allows. */
    private void settle(Blueprint b) {
        boolean outlying = b.function().equals("mill") || b.function().equals("farm");
        double best = Double.MAX_VALUE;
        int[] at = null;
        for (int attempt = 0; attempt < 1600; attempt++) {
            int turns = rng.nextInt(4);
            int x = rng.nextInt(-44, 45);
            int z = rng.nextInt(-44, 45);
            int mx = x + b.sizeX(turns) - 1;
            int mz = z + b.sizeZ(turns) - 1;
            if (!inPlateau(x, z) || !inPlateau(mx, mz) || !inPlateau(x, mz) || !inPlateau(mx, z)) {
                continue;
            }
            SitePlan.Piece p = new SitePlan.Piece(b, frame.x() + x, frame.z() + z, frame.groundY(), turns, Look.PLAIN);
            int dx = p.doorX() - frame.x();
            int dz = p.doorZ() - frame.z();
            double[] road = nearestRoad(p.doorX(), p.doorZ());
            double toRoad = road[2];
            // The road must be ahead of the door, not behind the house.
            double ahead = (road[0] - p.doorX()) * SiteFrame.DX[turns] + (road[1] - p.doorZ()) * SiteFrame.DZ[turns];
            if (toRoad < 3 || toRoad > (outlying ? 28 : 16) || ahead < 0.75 * toRoad - 1) {
                continue;
            }
            double score = Math.hypot(dx, dz) * (outlying ? -0.5 : 1) + 1.6 * toRoad + 5 * rng.nextDouble();
            if (score < best && free(x, z, mx, mz, 3)) {
                best = score;
                at = new int[] {x, z, turns};
            }
        }
        if (at != null) {
            SitePlan.Piece p = put(b, at[0], at[1], at[2]);
            double[] road = nearestRoad(p.doorX(), p.doorZ());
            lane(p.doorX() - frame.x(), p.doorZ() - frame.z(), (int) Math.round(road[0]) - frame.x(),
                    (int) Math.round(road[1]) - frame.z(), at[2]);
        }
    }

    private boolean inPlateau(int x, int z) {
        return x * x + z * z < sq(frame.plateau() - 3);
    }

    private double[] nearestRoad(int bx, int bz) {
        double best = 1e9;
        double rx = 0;
        double rz = 0;
        for (int cz = -1; cz <= 1; cz++) {
            for (int cx = -1; cx <= 1; cx++) {
                for (int i : roads.index.near(Math.floorDiv(bx, 16) + cx, Math.floorDiv(bz, 16) + cz)) {
                    double q = Math.hypot(roads.x[i] - bx, roads.z[i] - bz);
                    if (q < best) {
                        best = q;
                        rx = roads.x[i];
                        rz = roads.z[i];
                    }
                }
            }
        }
        return new double[] {rx, rz, best};
    }

    /** Worn path from a door to the road: straight out first, then across. */
    private void lane(int x, int z, int tx, int tz, int side) {
        boolean alongX = SiteFrame.DX[side] != 0;
        while (x != tx || z != tz) {
            path(x, z);
            if (alongX ? x != tx : z == tz) {
                x += Integer.signum(tx - x);
            } else {
                z += Integer.signum(tz - z);
            }
        }
    }

    private void path(int x, int z) {
        for (int dz = 0; dz <= 1; dz++) {
            for (int dx = 0; dx <= 1; dx++) {
                if (at(x + dx, z + dz) == Ground.WILD) {
                    set(x + dx, z + dz, Ground.TRACK);
                }
            }
        }
    }

    private void stalls(int count, int radius) {
        for (int i = 0, placed = 0; i < 60 && placed < count; i++) {
            Blueprint b = kit.get(rng.nextBoolean() ? "village/stall_a" : "village/stall_b");
            int turns = rng.nextInt(4);
            int x = rng.nextInt(-radius - 6, radius + 1);
            int z = rng.nextInt(-radius - 6, radius + 1);
            int mx = x + b.sizeX(turns) - 1;
            int mz = z + b.sizeZ(turns) - 1;
            if (clear(x - 1, z - 1, mx + 1, mz + 1)) {
                put(b, x, z, turns);
                placed++;
            }
        }
    }

    /** Open-field strips on gentle ground around the settlement, hedged in and following the slope. */
    private void fields(int count, int from, int to) {
        for (int i = 0, placed = 0; i < 260 && placed < count; i++) {
            boolean alongX = rng.nextBoolean();
            int w = alongX ? rng.nextInt(18, 31) : rng.nextInt(11, 18);
            int d = alongX ? rng.nextInt(11, 18) : rng.nextInt(18, 31);
            double angle = rng.nextDouble() * 2 * Math.PI;
            double r = from + rng.nextDouble() * (to - from);
            int x = (int) Math.round(r * StrictMath.cos(angle)) - w / 2;
            int z = (int) Math.round(r * StrictMath.sin(angle)) - d / 2;
            if (!arable(x, z, x + w, z + d)) {
                continue;
            }
            for (int pz = z; pz <= z + d; pz++) {
                for (int px = x; px <= x + w; px++) {
                    boolean edge = px == x || pz == z || px == x + w || pz == z + d;
                    boolean gap = edge && (alongX ? Math.abs(pz - z - d / 2) <= 1 : Math.abs(px - x - w / 2) <= 1);
                    set(px, pz, gap ? Ground.VERGE : edge ? Ground.HEDGE : Ground.FIELD);
                }
            }
            placed++;
        }
    }

    private boolean arable(int x0, int z0, int x1, int z1) {
        if (!lie.fertile(frame.x() + (x0 + x1) / 2, frame.z() + (z0 + z1) / 2)) {
            return false;
        }
        int lo = Integer.MAX_VALUE;
        int hi = Integer.MIN_VALUE;
        for (int z = z0 - 2; z <= z1 + 2; z++) {
            for (int x = x0 - 2; x <= x1 + 2; x++) {
                if (Math.max(Math.abs(x), Math.abs(z)) >= reach || at(x, z) != Ground.WILD || !open(x, z)) {
                    return false;
                }
                int y = lie.ground(frame.x() + x, frame.z() + z);
                lo = Math.min(lo, y);
                hi = Math.max(hi, y);
                if (hi - lo > 5) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---- castle ----

    private void castle() {
        int side = Integer.numberOfTrailingZeros(frame.gates());
        walls("castle", CASTLE_WALL, 1 << side, false);
        // Laid out with the gate to the south, then turned with it.
        turned("castle/keep", -9, -23, 0, side);
        turned("castle/great_hall", -23, -8, 3, side);
        turned("castle/barracks", 14, -4, 1, side);
        turned("castle/stable", 10, 16, 2, side);
        turned("castle/forge", -22, 14, 3, side);
        turned("village/well", 4, 3, 0, side);
        for (int z = -CASTLE_WALL + 3; z <= CASTLE_WALL - 3; z++) {
            for (int x = -CASTLE_WALL + 3; x <= CASTLE_WALL - 3; x++) {
                if (at(x, z) == Ground.WILD) {
                    set(x, z, Ground.VERGE);
                }
            }
        }
        for (int d = 0; d <= CASTLE_WALL + 8; d++) {
            for (int w = -2; w <= 2; w++) {
                pave(SiteFrame.DX[side] * d + SiteFrame.DZ[side] * w, SiteFrame.DZ[side] * d + SiteFrame.DX[side] * w, Ground.ROAD);
            }
        }
        disc(0, 0, 8, Ground.ROAD);
        fields(3, 62, 80);
    }

    private void turned(String name, int x, int z, int turns, int side) {
        Blueprint b = kit.get(name);
        int w = b.sizeX(turns);
        int d = b.sizeZ(turns);
        int px = switch (side) {
            case 0 -> x;
            case 1 -> -(z + d - 1);
            case 2 -> -(x + w - 1);
            default -> z;
        };
        int pz = switch (side) {
            case 0 -> z;
            case 1 -> x;
            case 2 -> -(z + d - 1);
            default -> -(x + w - 1);
        };
        put(b, px, pz, turns + side & 3);
    }

    /** Square curtain wall centred on the site: corner towers, five-block wall modules and gatehouses. */
    private void walls(String set, int line, int gates, boolean mural) {
        Blueprint wall = kit.get(set + "/wall");
        Blueprint gate = kit.get(set + "/gatehouse");
        Blueprint tower = kit.get(set + "/corner_tower");
        int half = line - 5;
        for (int s = 0; s < 4; s++) {
            // Along the wall, left to right seen from outside; outwards is the side's own direction.
            int corner = tower.width() / 2;
            int cx = SiteFrame.DX[s] * line + SiteFrame.DZ[s] * line;
            int cz = SiteFrame.DZ[s] * line - SiteFrame.DX[s] * line;
            put(tower, cx - corner, cz - corner, s);
            boolean gated = (gates >> s & 1) != 0;
            for (int a = -half; a < half; a += wall.width()) {
                if (gated && a + wall.width() > -gate.width() / 2 && a <= gate.width() / 2) {
                    continue;
                }
                if (mural && (a == -half + 20 || a == half - 29)) {
                    along(kit.get(set + "/mural_tower"), a, line, s);
                    a += wall.width();
                } else {
                    along(wall, a, line, s);
                }
            }
            if (gated) {
                along(gate, -(gate.width() / 2), line, s);
            }
        }
    }

    /** Places a wall piece whose outer face looks towards {@code side}, {@code a} blocks along the wall. */
    private void along(Blueprint b, int a, int line, int side) {
        int front = line + 2 + (b.depth() - 5) / 2;
        int x0 = a;
        int x1 = a + b.width() - 1;
        int z0 = front - b.depth() + 1;
        int[] p = spin(x0, z0, side);
        int[] q = spin(x1, front, side);
        put(b, Math.min(p[0], q[0]), Math.min(p[1], q[1]), side);
    }

    private static int[] spin(int x, int z, int side) {
        return switch (side) {
            case 0 -> new int[] {x, z};
            case 1 -> new int[] {-z, x};
            case 2 -> new int[] {-x, -z};
            default -> new int[] {z, -x};
        };
    }

    // ---- town ----

    private void town() {
        walls("town", TOWN_WALL, 0b1111, true);
        for (int s = 0; s < 4; s++) {
            for (int d = 0; d <= TOWN_WALL + 8; d++) {
                for (int w = -3; w <= 3; w++) {
                    int[] p = spin(w, d, s);
                    pave(p[0], p[1], Ground.HIGHWAY);
                }
            }
            // Past the corner it runs on to the back lane at one end, so that the corner houses have a street to open on.
            for (int a = -RING_STREET - 2; a <= (layout >= 2 ? 54 : RING_STREET + 2); a++) {
                for (int w = -2; w <= 2; w++) {
                    int[] p = spin(a, RING_STREET + w, s);
                    pave(p[0], p[1], Ground.ROAD);
                }
            }
            for (int a = -57; a <= 57; a++) {
                for (int w = 0; w <= 2; w++) {
                    int[] p = spin(a, 55 + w, s);
                    pave(p[0], p[1], Ground.TRACK);
                }
            }
        }
        for (int z = -13; z <= 13; z++) {
            for (int x = -13; x <= 13; x++) {
                pave(x, z, Ground.PLAZA);
            }
        }
        // The square: guild hall and church face each other across it, the inn keeps the corner.
        int turn = rng.nextInt(4);
        face("town/guild_hall", 4 + rng.nextInt(2), 14, 0, turn);
        face("town/church", 5, 14, 0, turn + 2);
        face("town/inn", -19, 14, 0, turn);
        face("town/smithy", 38, RING_STREET + 3, 0, turn + 1);
        turned("village/well", -2, -2, 0, 0);
        String[] houses = {"town/house_a", "town/house_b", "town/house_a", "town/house_c", "town/house_b"};
        for (int s = 0; s < 4; s++) {
            // Around the square, along the main streets, then the ring street from both sides.
            row(houses, -35, -4, 14, 0, s);
            row(houses, 4, 35, 14, 0, s);
            row(houses, -35, -14, 4, 1, s);
            row(houses, 14, 35, 4, 1, s);
            row(houses, -35, 35, RING_STREET - 3, 2, s);
            row(houses, layout >= 2 ? 3 - RING_STREET : -53, -4, RING_STREET + 3, 0, s);
            row(houses, 4, 53, RING_STREET + 3, 0, s);
            row(houses, 41, 53, 4, 1, s);
            row(houses, -53, -41, 4, 1, s);
        }
        for (int z = -57; z <= 57; z++) {
            for (int x = -57; x <= 57; x++) {
                if (at(x, z) == Ground.WILD) {
                    set(x, z, Ground.VERGE);
                }
            }
        }
        stalls(6, 10);
        fields(6, 106, 122);
    }

    private void face(String name, int along, int line, int kind, int side) {
        Blueprint b = kit.get(name);
        frontage(b, along, line, kind, side & 3, true);
    }

    /**
     * Fills a street front with houses, wall to wall.
     *
     * @param kind 0: houses beyond the line looking back at the centre; 1: the same beside a street running outwards;
     *             2: houses inside the line looking out
     */
    private void row(String[] houses, int from, int to, int line, int kind, int side) {
        int a = from;
        while (a <= to) {
            Blueprint b = kit.get(houses[rng.nextInt(houses.length)]);
            if (a + b.width() - 1 > to) {
                b = kit.get("town/house_a");
                if (a + b.width() - 1 > to) {
                    return;
                }
            }
            a += frontage(b, a, line, kind, side, false) ? b.width() + (rng.nextInt(4) == 0 ? 2 : 0) : 1;
        }
    }

    private boolean frontage(Blueprint b, int a, int line, int kind, int side, boolean must) {
        int x0;
        int z0;
        int x1;
        int z1;
        int facing;
        if (kind == 0) {
            x0 = a;
            x1 = a + b.width() - 1;
            z0 = line;
            z1 = line + b.depth() - 1;
            facing = side + 2;
        } else if (kind == 2) {
            x0 = a;
            x1 = a + b.width() - 1;
            z0 = line - b.depth() + 1;
            z1 = line;
            facing = side;
        } else {
            boolean east = a > 0;
            x0 = east ? line : -line - b.depth() + 1;
            x1 = east ? line + b.depth() - 1 : -line;
            z0 = east ? a : -a - b.width() + 1;
            z1 = z0 + b.width() - 1;
            facing = side + (east ? 1 : 3);
        }
        int[] p = spin(x0, z0, side);
        int[] q = spin(x1, z1, side);
        int mx = Math.min(p[0], q[0]);
        int mz = Math.min(p[1], q[1]);
        int nx = Math.max(p[0], q[0]);
        int nz = Math.max(p[1], q[1]);
        for (int z = mz; z <= nz; z++) {
            for (int x = mx; x <= nx; x++) {
                if (at(x, z) != Ground.WILD) {
                    if (must) {
                        throw new IllegalStateException("No room for " + b.id());
                    }
                    return false;
                }
            }
        }
        if (layout >= 2) {
            // A door needs a free step in front of it, now and when the neighbours build.
            int dx = mx + b.turnedX(b.door(), b.depth(), facing & 3);
            int dz = mz + b.turnedZ(b.door(), b.depth(), facing & 3);
            if (at(dx, dz) == Ground.BUILDING) {
                if (must) {
                    throw new IllegalStateException("No way into " + b.id());
                }
                return false;
            }
            if (at(dx, dz) == Ground.WILD) {
                set(dx, dz, Ground.VERGE);
            }
        }
        put(b, mx, mz, facing & 3);
        return true;
    }

    // ---- shared ----

    /** Villagers paint their own houses, but the chapel, the well and the barns are everybody's. */
    private Look look(Blueprint b) {
        if (layout < 3) {
            return Look.PLAIN;
        }
        return switch (b.function()) {
            case "chapel" -> frame.palette().landmark();
            case "housing", "market" -> frame.palette().house(rng).roofed("drawn");
            default -> frame.palette().base().roofed("drawn");
        };
    }

    private SitePlan.Piece put(String name, int x, int z, int turns) {
        return put(kit.get(name), x, z, turns);
    }

    private SitePlan.Piece put(Blueprint b, int x, int z, int turns) {
        SitePlan.Piece p = new SitePlan.Piece(b, frame.x() + x, frame.z() + z, frame.groundY(), turns, look(b));
        pieces.add(p);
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

    /** Whether a plot and a margin around it are level, dry, unbuilt and off the road. */
    private boolean free(int x0, int z0, int x1, int z1, int margin) {
        return clear(x0 - margin, z0 - margin, x1 + margin, z1 + margin);
    }

    private boolean clear(int x0, int z0, int x1, int z1) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                Ground g = at(x, z);
                boolean square = g == Ground.PLAZA && frame.info().site().type() == SettlementType.TOWN;
                if (!square && (g != Ground.WILD && g != Ground.TRACK || !open(x, z))) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean open(int x, int z) {
        return lie.open(frame.x() + x, frame.z() + z);
    }

    /**
     * Lights every street, lane and green that has no lamp yet, so that nobody walks home in the dark. Comes after everything
     * else and takes one column each, so a world of the third edition that was begun without these
     * lamps can go on with them: nothing else moves, and no lamp is ever cut in half between old land and new.
     */
    private void lamps(SplittableRandom random) {
        boolean village = frame.info().site().type() == SettlementType.VILLAGE;
        // Footpaths round the inner wall of a castle are too narrow to stand a lamp on.
        boolean paths = layout >= 4 && frame.info().site().type() == SettlementType.CASTLE;
        int every = frame.info().site().type() == SettlementType.TOWN ? 12 : 10;
        Blueprint lamp = kit.get("town/lamp");
        List<int[]> lit = new ArrayList<>();
        for (SitePlan.Piece p : pieces) {
            if (p.blueprint() == lamp) {
                lit.add(new int[] {p.x() - frame.x(), p.z() - frame.z()});
            }
        }
        int before = lit.size();
        List<int[]> spots = new ArrayList<>();
        for (int z = -frame.plateau(); z <= frame.plateau(); z++) {
            for (int x = -frame.plateau(); x <= frame.plateau(); x++) {
                if (inPlateau(x, z) && (village ? wayside(x, z) : kerb(x, z) || paths && beside(x, z)) && clearOfHouses(x, z)) {
                    spots.add(new int[] {x, z});
                }
            }
        }
        // Where people walk is known before the first lamp stands, for a lamp counts as a building from then on.
        List<int[]> better = spots.stream().filter(q -> !inTheWay(q[0], q[1])).toList();
        List<int[]> chosen = light(spots, lit, every, random);
        // A lamp that would stand in the way is left out rather than never drawn, or all the others would move with it.
        for (int[] q : chosen) {
            if (!better.contains(q)) {
                misplaced.add(new SitePlan.Piece(lamp, frame.x() + q[0], frame.z() + q[1], frame.groundY(), 0, frame.palette().base()));
            }
        }
        chosen.removeIf(q -> !better.contains(q));
        lit.subList(before, lit.size()).clear();
        lit.addAll(chosen);
        // Its light is made up for from the side of the road.
        chosen.addAll(light(new ArrayList<>(better), lit, every, random));
        for (int[] at : chosen) {
            pieces.add(new SitePlan.Piece(lamp, frame.x() + at[0], frame.z() + at[1], frame.groundY(), 0, frame.palette().base()));
            set(at[0], at[1], Ground.BUILDING);
        }
    }

    /** Draws lots among the spots until every one of them has a lamp nearby. Uses up the spots and adds to what is lit. */
    private static List<int[]> light(List<int[]> spots, List<int[]> lit, int every, SplittableRandom random) {
        List<int[]> out = new ArrayList<>();
        while (!spots.isEmpty()) {
            int[] at = spots.get(random.nextInt(spots.size()));
            if (lit.stream().allMatch(l -> Math.hypot(l[0] - at[0], l[1] - at[1]) >= every)) {
                out.add(at);
                lit.add(at);
            }
            spots.removeIf(q -> Math.hypot(q[0] - at[0], q[1] - at[1]) < every || q == at);
        }
        return out;
    }

    /** Whether a lamp there would have to be walked around: before or behind a gate, or in the middle of a street's end. */
    private boolean inTheWay(int x, int z) {
        for (SitePlan.Piece p : pieces) {
            if (p.blueprint().function().equals("gate")) {
                int[] to = GroundPlan.unspin(frame.x() + x - p.doorX(), frame.z() + z - p.doorZ(), p.turns());
                if (Math.abs(to[0]) <= PASSAGE && to[1] >= -APPROACH && to[1] <= APPROACH) {
                    return true;
                }
            }
        }
        if (!at(x, z).isRoad()) {
            return false;
        }
        for (int s = 0; s < 4; s++) {
            int dx = SiteFrame.DX[s];
            int dz = SiteFrame.DZ[s];
            if (!at(x + dx, z + dz).isRoad() && at(x - dx, z - dz).isRoad()) {
                // Along the edge the street goes on for long; across its end it is soon over on both sides.
                int left = run(x, z, dz, dx);
                int right = run(x, z, -dz, -dx);
                if (left + right < WIDEST && left > 0 && right > 0 && Math.min(left, right) > (left + right) / 4) {
                    return true;
                }
            }
        }
        return false;
    }

    /** How far the street goes on in a direction. */
    private int run(int x, int z, int dx, int dz) {
        int n = 0;
        while (n < WIDEST && at(x + (n + 1) * dx, z + (n + 1) * dz).isRoad()) {
            n++;
        }
        return n;
    }

    /** Whether a column is the edge of a street that stays wide enough to pass. */
    private boolean kerb(int x, int z) {
        if (!at(x, z).isRoad()) {
            return false;
        }
        for (int s = 0; s < 4; s++) {
            int dx = SiteFrame.DX[s];
            int dz = SiteFrame.DZ[s];
            Ground side = at(x + dx, z + dz);
            if ((side == Ground.BUILDING || side == Ground.VERGE || side == Ground.WILD || side == Ground.MOAT) && at(x - dx, z - dz).isRoad() && at(x - 2 * dx, z - 2 * dz).isRoad()) {
                return true;
            }
        }
        return false;
    }

    /** Whether a column is grass inside the walls right beside a path. */
    private boolean beside(int x, int z) {
        return at(x, z) == Ground.VERGE && (at(x + 1, z).isRoad() || at(x - 1, z).isRoad() || at(x, z + 1).isRoad() || at(x, z - 1).isRoad());
    }

    /** Whether a column is free ground right beside a path or a road that runs through the village. */
    private boolean wayside(int x, int z) {
        if (at(x, z) != Ground.WILD || !open(x, z)) {
            return false;
        }
        for (int s = 0; s < 4; s++) {
            int nx = x + SiteFrame.DX[s];
            int nz = z + SiteFrame.DZ[s];
            if (at(nx, nz).isRoad() || !open(nx, nz) && nearestRoad(frame.x() + nx, frame.z() + nz)[2] < 5) {
                return true;
            }
        }
        return false;
    }

    /** Whether a column is out of the way of every door and not in the passage of a gate, which counts as street. */
    private boolean clearOfHouses(int x, int z) {
        int bx = frame.x() + x;
        int bz = frame.z() + z;
        if (lots.stream().anyMatch(l -> l.holds(bx, bz))) {
            return false;
        }
        for (SitePlan.Piece p : pieces) {
            if (bx >= p.x() && bx <= p.maxX() && bz >= p.z() && bz <= p.maxZ()) {
                return false;
            }
            if (Math.abs(p.doorX() - frame.x() - x) + Math.abs(p.doorZ() - frame.z() - z) <= 3) {
                return false;
            }
            // Nothing stands in the way of whoever rides up to a stronghold's gate or to the steps of its keep.
            String use = p.blueprint().function();
            if (layout >= 5 && frame.info().site().type() == SettlementType.CASTLE && (use.equals("gate") || use.equals("keep"))) {
                int[] to = GroundPlan.unspin(bx - p.doorX(), bz - p.doorZ(), p.turns());
                if (Math.abs(to[0]) <= (use.equals("gate") ? 2 : 7) && to[1] >= 0 && to[1] <= 17) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Keeps a strip of clear ground around everything built. */
    private void verges() {
        byte[] old = cover.clone();
        int w = 2 * reach + 1;
        for (int z = 3; z < w - 3; z++) {
            for (int x = 3; x < w - 3; x++) {
                if (old[z * w + x] == 0) {
                    search:
                    for (int dz = -3; dz <= 3; dz++) {
                        for (int dx = -3; dx <= 3; dx++) {
                            byte g = old[(z + dz) * w + x + dx];
                            if (g != 0 && g != (byte) Ground.HEDGE.ordinal() && g != (byte) Ground.VERGE.ordinal()) {
                                cover[z * w + x] = (byte) Ground.VERGE.ordinal();
                                break search;
                            }
                        }
                    }
                }
            }
        }
    }

    private void disc(int cx, int cz, int r, Ground g) {
        for (int z = -r; z <= r; z++) {
            for (int x = -r; x <= r; x++) {
                if (x * x + z * z <= r * r + r) {
                    pave(cx + x, cz + z, g);
                }
            }
        }
    }

    private void pave(int x, int z, Ground g) {
        if (at(x, z) != Ground.BUILDING || g == Ground.HIGHWAY || g == Ground.ROAD && frame.gate() > 0 && Math.max(Math.abs(x), Math.abs(z)) > CASTLE_WALL - 6) {
            set(x, z, g);
        }
    }

    private Ground at(int x, int z) {
        return Math.max(Math.abs(x), Math.abs(z)) > reach ? Ground.WILD : Ground.of(cover[(z + reach) * (2 * reach + 1) + x + reach]);
    }

    private void set(int x, int z, Ground g) {
        if (Math.max(Math.abs(x), Math.abs(z)) <= reach) {
            cover[(z + reach) * (2 * reach + 1) + x + reach] = (byte) g.ordinal();
        }
    }

    private static int sq(int v) {
        return v * v;
    }
}
