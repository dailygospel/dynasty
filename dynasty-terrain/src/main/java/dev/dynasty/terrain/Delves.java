package dev.dynasty.terrain;

import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * Digs the places under the land. Every place of interest that is neither a ruin nor an outlaw camp gets a door near it and
 * rooms behind that door, joined at random but always in an order that makes sense: something small, something to think about,
 * a hall that has to be held, and whoever owns it all.
 */
final class Delves {
    /** Blocks around a place of interest in which its door may lie. */
    private static final int WANDER = 150;
    /** Sites looked at more closely, and blocks between them. */
    private static final int SITES = 5;
    private static final int APART = 45;
    /** Blocks of earth that cover every room at least. */
    private static final int COVER = 3;
    private static final int MOST_STAIRS = 5;
    private static final int TRIES = 24;
    private static final int[] EAST = {0, -1, 0, 1};
    private static final int[] SOUTH = {1, 0, -1, 0};
    /** The middle of a mouth template's ground. */
    private static final int MIDDLE_X = 12;
    private static final int MIDDLE_Z = 24;

    /** What the search needs to know about the land. */
    interface Lie {
        /** Surface plane, or a negative number where the ground is unfit: wet, or too near a road. */
        double fit(int x, int z);

        /** Lowest block plane that is still ground, lakes and rivers included. */
        int ground(int x, int z);
    }

    /** What rooms must keep away from. */
    private record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        static Box of(SitePlan.Piece p) {
            int low = p.y() - p.blueprint().sink();
            return new Box(p.x(), low, p.z(), p.maxX(), low + p.blueprint().height() - 1, p.maxZ());
        }

        boolean meets(Box o) {
            return x0 <= o.x1 && o.x0 <= x1 && y0 <= o.y1 && o.y0 <= y1 && z0 <= o.z1 && o.z0 <= z1;
        }
    }

    private final Blueprints kit;
    private final Lie lie;
    private final List<SitePlan> settled;
    private final Vault vault;
    /** Whatever of other places under the land is settled already, and their doors. */
    private final List<Box> taken = new ArrayList<>();
    private final List<int[]> doors = new ArrayList<>();

    private Delves(Blueprints kit, List<SitePlan> settled, Vault vault, Lie lie) {
        this.kit = kit;
        this.settled = settled;
        this.vault = vault;
        this.lie = lie;
    }

    /**
     * @param kind a kind of place
     * @return the rooms it is built of; null if there is nothing under it
     */
    static String style(PointOfInterest.Kind kind) {
        return switch (kind) {
            case IMPERIAL_VAULT -> "vault";
            case BARROW -> "barrow";
            case BLIGHTED_MINE -> "mine";
            case MONSTER_LAIR -> "lair";
            case LEY_WELL -> "well";
            case HERMIT_SHRINE -> "crypt";
            case RUIN, BANDIT_HIDEOUT -> null;
        };
    }

    /**
     * @param map continent
     * @param home the first village; the further from it, the harder a place is
     * @param settled where people live
     * @param vault the first vault
     * @param streams dice
     * @param lie the land
     * @return what lies under it, in the order of the map
     */
    static List<Delve> dig(ContinentMap map, SettlementInfo home, List<SitePlan> settled, Vault vault, RandomStreams streams, Lie lie) {
        Delves all = new Delves(Blueprints.load("delve"), settled, vault, lie);
        List<PointOfInterest> places = map.pointsOfInterest();
        List<Integer> near = IntStream.range(0, places.size()).filter(i -> style(places.get(i).kind()) != null).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> StrictMath.hypot(places.get(i).x() - home.site().x(), places.get(i).z() - home.site().z())).thenComparing(i -> i)).toList();
        Delve[] out = new Delve[places.size()];
        IntStream.range(0, near.size()).parallel().forEach(rank -> {
            int i = near.get(rank);
            out[i] = all.dig(i, places.get(i), 1 + rank * Delve.TIERS / near.size(), streams.stream("terrain/delve", i));
        });
        // Everybody has dug without looking at the others. Where two have met, the one that comes later digs again.
        for (int rank = 0; rank < near.size(); rank++) {
            int i = near.get(rank);
            if (out[i] != null && all.runsIntoOthers(out[i])) {
                out[i] = all.dig(i, places.get(i), 1 + rank * Delve.TIERS / near.size(), streams.stream("terrain/delve", i));
            }
            if (out[i] != null) {
                out[i].rooms().forEach(r -> all.taken.add(Box.of(r.piece())));
                all.doors.add(new int[] {out[i].x(), out[i].z()});
            }
        }
        return java.util.Arrays.stream(out).filter(java.util.Objects::nonNull).toList();
    }

    private boolean runsIntoOthers(Delve d) {
        return crowded(d.x(), d.z()) || d.rooms().stream().map(r -> Box.of(r.piece())).anyMatch(b -> taken.stream().anyMatch(b::meets));
    }

    /** Whether somebody else's door is so close that both hills would run into each other. */
    private boolean crowded(int x, int z) {
        return doors.stream().anyMatch(o -> StrictMath.hypot(o[0] - x, o[1] - z) < 90);
    }

    private Delve dig(int place, PointOfInterest p, int tier, SplittableRandom rng) {
        String style = style(p.kind());
        for (int[] at : level(p, rng)) {
            int y = (int) Math.round(lie.fit(at[0], at[1]));
            int turns = facing(at[0], at[1]);
            Blueprint door = kit.get(style + "/mouth");
            SitePlan.Piece mouth = new SitePlan.Piece(door, at[0] - door.turnedX(MIDDLE_X, MIDDLE_Z, turns), at[1] - door.turnedZ(MIDDLE_X, MIDDLE_Z, turns), y, turns, Look.PLAIN);
            if (!clear(Box.of(mouth))) {
                continue;
            }
            // Where the land falls away or a lake lies near, one has to go deeper before there is room.
            for (int stairs = 1; stairs <= MOST_STAIRS; stairs++) {
                for (int n = 0; n < TRIES; n++) {
                    Digging d = new Digging(style, mouth, rng.split());
                    if (d.follow(script(tier, stairs, rng), 0, 0)) {
                        d.stores(tier > 2 ? 2 : 1);
                        List<Delve.Room> rooms = new ArrayList<>();
                        for (int i = 0; i < d.pieces.size(); i++) {
                            rooms.add(new Delve.Room(i, d.pieces.get(i).blueprint().function(), d.pieces.get(i)));
                        }
                        return new Delve(place, style, tier, at[0], at[1], y, rooms, d.arches);
                    }
                }
            }
        }
        return null;
    }

    /** The best ground near a place of interest, best first. */
    private List<int[]> level(PointOfInterest p, SplittableRandom rng) {
        record Site(int x, int z, double score) {
        }
        List<Site> all = new ArrayList<>();
        double turn = rng.nextDouble() * Math.PI * 2;
        for (int r = 0; r <= WANDER; r += 10) {
            int around = r == 0 ? 1 : Math.max(8, r / 5);
            for (int k = 0; k < around; k++) {
                double a = turn + k * Math.PI * 2 / around + r;
                int x = p.x() + (int) Math.round(r * StrictMath.cos(a));
                int z = p.z() + (int) Math.round(r * StrictMath.sin(a));
                double rough = rough(x, z);
                if (rough < 13) {
                    all.add(new Site(x, z, rough + r / 30.0));
                }
            }
        }
        all.sort(Comparator.comparingDouble(Site::score));
        List<int[]> out = new ArrayList<>();
        for (Site s : all) {
            if (out.size() < SITES && out.stream().noneMatch(o -> Math.hypot(o[0] - s.x, o[1] - s.z) < APART)) {
                out.add(new int[] {s.x, s.z});
            }
        }
        return out;
    }

    private double rough(int x, int z) {
        if (crowded(x, z)) {
            return 1e9;
        }
        double lo = 1e9;
        double hi = -1e9;
        for (int dz = -24; dz <= 24; dz += 8) {
            for (int dx = -24; dx <= 24; dx += 8) {
                double h = lie.fit(x + dx, z + dz);
                if (h < Waterways.SEA + 2) {
                    return 1e9;
                }
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        }
        for (SitePlan s : settled) {
            if (Math.max(Math.abs(s.info().site().x() - x), Math.abs(s.info().site().z() - z)) < s.reach() + 50) {
                return 1e9;
            }
        }
        return StrictMath.hypot(vault.x() - x, vault.z() - z) < 150 ? 1e9 : hi - lo;
    }

    /** Whether nobody lives over it and the first vault is elsewhere. */
    private boolean clear(Box b) {
        for (SitePlan s : settled) {
            int r = s.reach();
            if (s.info().site().x() - r <= b.x1 && b.x0 <= s.info().site().x() + r && s.info().site().z() - r <= b.z1 && b.z0 <= s.info().site().z() + r) {
                return false;
            }
        }
        return vault.pieces().stream().noneMatch(p -> Box.of(p).meets(b)) && taken.stream().noneMatch(b::meets);
    }

    /** Quarter turns with which the door looks downhill. */
    private int facing(int x, int z) {
        int best = 0;
        double least = Double.MAX_VALUE;
        for (int t = 0; t < 4; t++) {
            double h = lie.fit(x + EAST[t] * 24, z + SOUTH[t] * 24);
            if (h < least) {
                least = h;
                best = t;
            }
        }
        return best;
    }

    private static List<String> script(int tier, int stairs, SplittableRandom rng) {
        List<String> out = new ArrayList<>(List.of("link", "room", "link"));
        if (tier > 1) {
            out.addAll(List.of("room", "link"));
        }
        out.addAll(List.of("stair", "riddle", "link"));
        if (tier > 2 || rng.nextInt(3) == 0) {
            out.addAll(List.of("room", "link"));
        }
        for (int i = 1; i < stairs; i++) {
            out.add("stair");
        }
        out.addAll(List.of("hall", "link", "stair", "lord"));
        return out;
    }

    /** One attempt at joining rooms. */
    private final class Digging {
        private final String style;
        private final SplittableRandom rng;
        private final List<SitePlan.Piece> pieces = new ArrayList<>();
        private final List<SitePlan.Piece> arches = new ArrayList<>();
        private final List<Box> boxes = new ArrayList<>();
        private final java.util.Set<Spot> used = new java.util.HashSet<>();
        private int steps;

        Digging(String style, SitePlan.Piece mouth, SplittableRandom rng) {
            this.style = style;
            this.rng = rng;
            pieces.add(mouth);
            boxes.add(Box.of(mouth));
        }

        /** Puts the rest of a script behind a room; takes everything back that does not lead to its end. */
        boolean follow(List<String> script, int at, int from) {
            if (at == script.size()) {
                return true;
            }
            for (Spot way : shuffled(ways(pieces.get(from)))) {
                for (String name : shuffled(names(script.get(at)))) {
                    if (++steps > 260) {
                        return false;
                    }
                    if (join(way, name)) {
                        if (follow(script, at + 1, pieces.size() - 1)) {
                            return true;
                        }
                        pieces.removeLast();
                        arches.removeLast();
                        boxes.removeLast();
                        used.remove(way);
                    }
                }
            }
            return false;
        }

        /** Small rooms off the way, with something in them. */
        void stores(int most) {
            int left = most;
            for (int i = pieces.size() - 1; i > 0 && left > 0; i--) {
                String sort = pieces.get(i).blueprint().function();
                if (sort.equals("room") || sort.equals("hall")) {
                    for (Spot way : shuffled(ways(pieces.get(i)))) {
                        if (left > 0 && join(way, "store")) {
                            left--;
                        }
                    }
                }
            }
        }

        private List<Spot> ways(SitePlan.Piece p) {
            List<Spot> out = new ArrayList<>();
            boolean hall = p.blueprint().function().equals("hall");
            for (Anchor a : p.blueprint().anchors()) {
                // The way on from a hall is the one behind the grate.
                if (a.kind().equals("way/out") && !used.contains(p.spot(a)) && (!hall || a.side() == 2 || arches.size() >= pieces.size() - 1 && hasLord())) {
                    out.add(p.spot(a));
                }
            }
            return out;
        }

        private boolean hasLord() {
            return pieces.stream().anyMatch(p -> p.blueprint().function().equals("lord"));
        }

        private boolean join(Spot way, String name) {
            Blueprint b = kit.get(style + "/" + name);
            Anchor in = b.anchors().stream().filter(a -> a.kind().equals("way/in")).findFirst().orElseThrow();
            int turns = way.side() + 2 & 3;
            int x = way.x() + EAST[way.side()];
            int z = way.z() + SOUTH[way.side()];
            SitePlan.Piece p = new SitePlan.Piece(b, x - b.turnedX(in.x(), in.z(), turns), z - b.turnedZ(in.x(), in.z(), turns), way.y() + b.sink() - in.y(), turns, Look.PLAIN);
            Box box = Box.of(p);
            if (boxes.stream().anyMatch(box::meets) || !buried(box)) {
                return false;
            }
            pieces.add(p);
            boxes.add(box);
            used.add(way);
            Blueprint arch = kit.get(style + "/arch");
            boolean across = EAST[way.side()] == 0;
            arches.add(new SitePlan.Piece(arch, across ? x - 1 : Math.min(x, way.x()), across ? Math.min(z, way.z()) : z - 1, way.y(), turns, Look.PLAIN));
            return true;
        }

        private boolean buried(Box b) {
            for (int z = b.z0; z <= b.z1 + 3; z += 4) {
                for (int x = b.x0; x <= b.x1 + 3; x += 4) {
                    if (lie.ground(Math.min(x, b.x1), Math.min(z, b.z1)) < b.y1 + COVER) {
                        return false;
                    }
                }
            }
            return clear(b);
        }

        private <T> List<T> shuffled(List<T> all) {
            List<T> out = new ArrayList<>(all);
            for (int i = out.size() - 1; i > 0; i--) {
                java.util.Collections.swap(out, i, rng.nextInt(i + 1));
            }
            return out;
        }

        private List<String> names(String sort) {
            return switch (sort) {
                case "link" -> List.of("pass", "bend_e", "bend_w");
                case "room" -> List.of("room_a", "room_b", "room_c");
                default -> List.of(sort);
            };
        }
    }
}
