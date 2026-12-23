package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;

/** Draws up a castle: a curtain wall around a bailey, with keep, hall and yards wherever they found room along it. */
final class CastlePlanner extends GroundPlan {
    static final int REACH = 84;
    /** How far a corner may lie from the centre, so that the road around stays clear of it. */
    private static final double FARTHEST = 48.4;
    /** Steps from the wall's middle to the first building. */
    private static final int INNER = 4;

    private int west;
    private int east;
    private int north;
    private int south;

    private CastlePlanner(Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        super(REACH, kit, rng, palette);
    }

    /**
     * @param side where the gate is
     * @return a castle, or null if none could be drawn
     */
    static GroundPlan draw(int side, Blueprints kit, SplittableRandom rng, Looks.Palette palette) {
        for (int i = 0; i < 1500; i++) {
            CastlePlanner c = new CastlePlanner(kit, rng.split(), palette);
            if (c.build(side)) {
                return c;
            }
        }
        return null;
    }

    private boolean build(int side) {
        west = 24 + rng.nextInt(11);
        east = 24 + rng.nextInt(11);
        north = 24 + rng.nextInt(11);
        south = 24 + rng.nextInt(11);
        int[][] corners = {{-west, -north}, {east, -north}, {east, south}, {-west, south}};
        for (int[] c : corners) {
            if (Math.hypot(Math.abs(c[0]) + 4, Math.abs(c[1]) + 4) > FARTHEST) {
                return false;
            }
        }
        List<Edge> edges = edges(corners);
        if (!edges.stream().allMatch(e -> fits(e.to() - e.from() - 9))) {
            return false;
        }
        Integer[] gates = new Integer[4];
        Edge front = edges.stream().filter(e -> e.side() == side).findFirst().orElseThrow();
        int at = rng.nextInt(-12, 13);
        if (!gated(front, at)) {
            return false;
        }
        gates[edges.indexOf(front)] = at;
        List<int[]> street = new ArrayList<>(List.of(spin(at, front.line() + 7, side), spin(at, 0, side)));
        ways.add(new Way(side, at, street));
        street(street, 2, Ground.ROAD);
        if (at != 0) {
            street(List.of(spin(at, 0, side), new int[] {0, 0}), 2, Ground.ROAD);
        }
        for (int z = -5; z <= 5; z++) {
            for (int x = -5; x <= 5; x++) {
                if (x * x + z * z < 18) {
                    pave(x, z, x, z, Ground.ROAD);
                }
            }
        }
        walls("castle", corners, edges, gates, rng.nextInt(3) == 0 ? "castle/corner_tower_b" : "castle/corner_tower", null);
        // The stair to the walls starts behind the gatehouse.
        int[] a = spin(at - 7, front.line() - 6, side);
        int[] z0 = spin(at + 7, front.line() - 8, side);
        pave(a[0], a[1], z0[0], z0[1], Ground.TRACK);
        Look roofed = palette.landmark();
        List<String> rest = new ArrayList<>(List.of("castle/barracks", "castle/stable", "castle/forge"));
        Collections.shuffle(rest, new Random(rng.nextLong()));
        List<String> all = new ArrayList<>(List.of("castle/keep", "castle/great_hall"));
        all.addAll(rest);
        for (String name : all) {
            if (!lodge(kit.get(name), roofed)) {
                return false;
            }
        }
        Blueprint well = kit.get("village/well");
        boolean sunk = false;
        for (int i = 0; i < 200 && !sunk; i++) {
            int x = rng.nextInt(-12, 13);
            int z = rng.nextInt(-12, 13);
            if (all(x - 1, z - 1, x + well.width(), z + well.depth(), Ground.WILD)) {
                put(well, x, z, 0, palette.base());
                sunk = true;
            }
        }
        for (Plot p : List.copyOf(plots)) {
            if (all.contains(p.blueprint().id().substring(p.blueprint().id().indexOf('/') + 1))) {
                tread(p.doorX(), p.doorZ());
            }
        }
        for (String name : new String[] {"town/yard_wood", "town/yard_goods", "town/yard_beds", "town/yard_goods", "town/yard_wood"}) {
            Blueprint b = kit.get(name);
            for (int i = 0; i < 60; i++) {
                int turns = rng.nextInt(4);
                int x = rng.nextInt(-west + INNER, east - INNER);
                int z = rng.nextInt(-north + INNER, south - INNER);
                if (inner(x, z) && inner(x + b.sizeX(turns), z + b.sizeZ(turns)) && all(x - 1, z - 1, x + b.sizeX(turns), z + b.sizeZ(turns), Ground.WILD)) {
                    put(b, x, z, turns, palette.base());
                    break;
                }
            }
        }
        for (int z = -north + 3; z <= south - 3; z++) {
            for (int x = -west + 3; x <= east - 3; x++) {
                if (at(x, z) == Ground.WILD) {
                    set(x, z, Ground.VERGE);
                }
            }
        }
        return sunk && connected();
    }

    private boolean inner(int x, int z) {
        return x >= -west + INNER && x <= east - INNER && z >= -north + INNER && z <= south - INNER;
    }

    /** Puts a building with its back near the wall and its door towards the middle. */
    private boolean lodge(Blueprint b, Look look) {
        List<int[]> fit = new ArrayList<>();
        int closest = INNER + 1;
        for (int turns = 0; turns < 4; turns++) {
            int w = b.sizeX(turns);
            int d = b.sizeZ(turns);
            for (int z = -north + INNER; z + d - 1 <= south - INNER; z++) {
                for (int x = -west + INNER; x + w - 1 <= east - INNER; x++) {
                    int behind = switch (turns) {
                        case 0 -> z + north;
                        case 1 -> east - x - w + 1;
                        case 2 -> south - z - d + 1;
                        default -> x + west;
                    };
                    if (behind > closest + 1 || !free(b, x, z, turns)) {
                        continue;
                    }
                    closest = Math.min(closest, behind);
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
        if (!all(x, z, x + b.sizeX(turns) - 1, z + b.sizeZ(turns) - 1, Ground.WILD)) {
            return false;
        }
        Plot p = new Plot(b, x, z, turns, Look.PLAIN);
        for (int k = 0; k < 3; k++) {
            int dx = p.doorX() + k * SiteFrame.DX[turns];
            int dz = p.doorZ() + k * SiteFrame.DZ[turns];
            if (at(dx, dz) == Ground.BUILDING || !inner(dx, dz)) {
                return false;
            }
        }
        return true;
    }
}
