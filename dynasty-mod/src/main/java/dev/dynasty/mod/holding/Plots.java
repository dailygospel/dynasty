package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.holding.Survey;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.SitePlan;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Whether there is room for a building somewhere in a holding, and how much ground one that stands there covers. */
final class Plots {
    /** Blocks beyond the last house that still belong to a place. */
    private static final int OUTSKIRTS = 16;
    /** Blocks the ground may rise and fall under a building. */
    private static final int SLOPE = 5;
    /** Layers of air inside a building that was put up by hand, before the roof is taken to be the end of it. */
    private static final int GAP = 6;
    /** How high somebody can build and still have it called one building. */
    private static final int HIGHEST = 40;
    /** Blocks a building may start below the corners that were marked. */
    private static final int MOST = 5;

    private Plots() {
    }

    /**
     * What became of the wish to build somewhere.
     *
     * @param no why not, in one word; empty if there is room
     * @param box space the building would take up
     */
    record Verdict(String no, Box box) {
    }

    /**
     * Looks a plot over.
     *
     * @param c campaign
     * @param level the land
     * @param here holding
     * @param function what is to be built
     * @param d blueprint
     * @param x lowest x
     * @param z lowest z
     * @return whether it can go there, standing on the ground as it lies
     */
    static Verdict look(Campaign c, ServerLevel level, SitePlan here, String function, Draft d, int x, int z) {
        int w = d.plan().sizeX(d.turns());
        int l = d.plan().sizeZ(d.turns());
        if (!level.hasChunksAt(x, z, x + w - 1, z + l - 1)) {
            return new Verdict("far", d.box(x, here.info().site().groundY(), z));
        }
        int[] ground = new int[w * l];
        for (int i = 0; i < ground.length; i++) {
            ground[i] = Footing.ground(level, x + i / l, z + i % l).getY();
        }
        Arrays.sort(ground);
        Box box = d.box(x, ground[ground.length / 2], z);
        String no = claim(c, here, function, box);
        if (no.isEmpty() && ground[ground.length - 1] - ground[0] > SLOPE) {
            no = "steep";
        }
        return new Verdict(no.isEmpty() ? clear(level, box, d.plan().sink()) : no, box);
    }

    /**
     * @param c campaign
     * @param here holding
     * @param function what is to be built
     * @param d blueprint
     * @param x lowest x
     * @param z lowest z
     * @return whether the plot belongs to the holding and is not built on, as far as its plan says
     */
    static boolean owned(Campaign c, SitePlan here, String function, Draft d, int x, int z) {
        return claim(c, here, function, d.box(x, here.info().site().groundY(), z)).isEmpty();
    }

    /** Whether the ground belongs to the holding and nothing of the place is in the way. */
    private static String claim(Campaign c, SitePlan here, String function, Box box) {
        int dx = Math.max(Math.abs(box.x0() - here.info().site().x()), Math.abs(box.x1() - here.info().site().x()));
        int dz = Math.max(Math.abs(box.z0() - here.info().site().z()), Math.abs(box.z1() - here.info().site().z()));
        if (Math.max(dx, dz) > here.reach() + OUTSKIRTS) {
            return "outside";
        }
        if (here.pieces().stream().anyMatch(p -> box.x0() <= p.maxX() && p.x() <= box.x1() && box.z0() <= p.maxZ() && p.z() <= box.z1())) {
            return "house";
        }
        Estate e = c.sim().state().estates().get(here.info().site().id());
        if (e != null && e.buildings().stream().map(Building::box).anyMatch(box::meets)) {
            return "overlap";
        }
        // A market belongs on the square, and a castle has nothing but its court.
        boolean square = function.equals("market") || function.equals("well") || here.info().site().type() == SettlementType.CASTLE;
        for (int x = box.x0(); x <= box.x1(); x++) {
            for (int z = box.z0(); z <= box.z1(); z++) {
                Ground g = here.coverAt(x, z);
                if (g == Ground.BUILDING) {
                    return "house";
                }
                if (g == Ground.MOAT) {
                    return "water";
                }
                if (g == Ground.PARAPET || g.isRoad() && !(square && g == Ground.PLAZA)) {
                    return "road";
                }
            }
        }
        return "";
    }

    /** Whether nobody has built there and no water runs through it. */
    private static String clear(ServerLevel level, Box box, int sink) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = box.x0(); x <= box.x1(); x++) {
            for (int z = box.z0(); z <= box.z1(); z++) {
                for (int y = box.y0() + sink - 1; y <= box.y1(); y++) {
                    BlockState s = level.getBlockState(at.set(x, y, z));
                    if (s.isAir()) {
                        continue;
                    }
                    if (!s.getFluidState().isEmpty()) {
                        return "water";
                    }
                    if (s.hasBlockEntity() || y >= box.y0() + sink && !gives(level, at, s)) {
                        return "blocked";
                    }
                }
            }
        }
        return "";
    }

    /** What builders clear away without asking: earth, rock, trees and whatever grows. */
    static boolean gives(ServerLevel level, BlockPos at, BlockState s) {
        return s.getCollisionShape(level, at).isEmpty() || s.getBlock() instanceof LeavesBlock || s.is(BlockTags.LOGS) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)
                || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SNOW) || s.is(BlockTags.STONE_ORE_REPLACEABLES)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.FARMLAND) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE);
    }

    /**
     * Measures a building that somebody put up themselves.
     *
     * @param c campaign
     * @param level the land
     * @param here holding
     * @param function what it is meant to be
     * @param a one corner
     * @param b the corner across from it
     * @return the space it takes up, from its lowest marked corner to its ridge, and why it cannot be entered, if so
     */
    static Verdict mark(Campaign c, ServerLevel level, SitePlan here, String function, BlockPos a, BlockPos b) {
        Box flat = Box.between(a.getX(), Math.min(a.getY(), b.getY()), a.getZ(), b.getX(), Math.min(a.getY(), b.getY()), b.getZ());
        if (Math.min(flat.width(), flat.depth()) < Survey.SMALLEST) {
            return new Verdict("small", flat);
        }
        if (Math.max(flat.width(), flat.depth()) > Survey.LARGEST) {
            return new Verdict("large", flat);
        }
        if (Math.abs(a.getY() - b.getY()) > MOST || !level.hasChunksAt(flat.x0(), flat.z0(), flat.x1(), flat.z1())) {
            return new Verdict("far", flat);
        }
        // Whoever marks the corners of the roof means the house below it.
        int low = flat.y0();
        for (int x = flat.x0(); x <= flat.x1(); x++) {
            for (int z = flat.z0(); z <= flat.z1(); z++) {
                low = Math.min(low, Footing.guess(x, z).getY() - 1);
            }
        }
        low = Math.max(low, flat.y0() - HIGHEST);
        int top = flat.y0();
        for (int y = flat.y0(); y <= low + HIGHEST && y - top <= GAP; y++) {
            if (stands(level, flat, y)) {
                top = y;
            }
        }
        Box box = new Box(flat.x0(), low, flat.z0(), flat.x1(), top, flat.z1());
        return new Verdict(claim(c, here, function, box), box);
    }

    private static boolean stands(ServerLevel level, Box flat, int y) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = flat.x0(); x <= flat.x1(); x++) {
            for (int z = flat.z0(); z <= flat.z1(); z++) {
                if (!level.getBlockState(at.set(x, y, z)).isAir()) {
                    return true;
                }
            }
        }
        return false;
    }
}
