package dev.dynasty.mod.gametest;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Looks at blocks the way a critical player does: does anything hang in the air, would anything fall off or change its
 * shape when touched, and can a body really walk, climb and stand where the design says it can.
 */
final class Surveyor {
    /** Half the width and the full height of a player. */
    private static final double HALF = 0.3;
    private static final double TALL = 1.8;
    /** What feet climb without a jump, and with one. */
    static final double STEP = 0.6;
    static final double JUMP = 1.25;
    private static final double EPS = 1e-4;
    private static final int GRID = 4;

    /**
     * Something a player would notice.
     *
     * @param kind what is wrong
     * @param pos where
     * @param what the block
     */
    record Flaw(String kind, BlockPos pos, String what) {
        @Override
        public String toString() {
            return kind + " " + what + " at " + pos.toShortString();
        }
    }

    /** A body's position on the quarter-block grid; height in sixteenths. */
    private record Feet(int x, int y, int z) {
    }

    private final ServerLevel level;
    private final BlockPos lo;
    private final BlockPos hi;
    private final Map<BlockPos, List<AABB>> solids = new HashMap<>();

    /**
     * @param level where
     * @param lo lowest corner to look at
     * @param hi highest corner to look at
     */
    Surveyor(ServerLevel level, BlockPos lo, BlockPos hi) {
        this.level = level;
        this.lo = lo;
        this.hi = hi;
    }

    private boolean within(BlockPos p) {
        return p.getX() >= lo.getX() && p.getY() >= lo.getY() && p.getZ() >= lo.getZ()
                && p.getX() <= hi.getX() && p.getY() <= hi.getY() && p.getZ() <= hi.getZ();
    }

    private static String name(BlockState s) {
        String full = s.toString();
        return full.replace("Block{minecraft:", "").replace("Block{", "").replace("}", "");
    }

    private boolean matter(BlockState s) {
        return !s.isAir() && s.getFluidState().createLegacyBlock() != s;
    }

    // ---- things that hang in the air

    /**
     * Groups of blocks that touch neither the ground nor anything that does. Meeting along an edge is not touching. Lilies
     * float by nature, and the sides of a red mushroom's cap are drawn that way.
     */
    List<Flaw> floating() {
        List<Flaw> out = adrift("floating", s -> matter(s) && !s.is(Blocks.LILY_PAD), p -> false);
        out.removeIf(f -> level.getBlockState(f.pos()).is(Blocks.RED_MUSHROOM_BLOCK));
        return out;
    }

    /** Timber that no unbroken timber joins to the ground, or to something firmer than leaves. */
    List<Flaw> looseTimber() {
        return adrift("loose timber", s -> s.is(BlockTags.LOGS), p -> {
            BlockState s = level.getBlockState(p);
            return matter(s) && !s.is(BlockTags.LOGS) && !(s.getBlock() instanceof LeavesBlock) && s.isSolid();
        });
    }

    private List<Flaw> adrift(String kind, Predicate<BlockState> member, Predicate<BlockPos> support) {
        Set<BlockPos> seen = new HashSet<>();
        List<Flaw> out = new ArrayList<>();
        for (BlockPos start : BlockPos.betweenClosed(lo, hi)) {
            if (!member.test(level.getBlockState(start)) || seen.contains(start)) {
                continue;
            }
            BlockPos first = start.immutable();
            boolean held = false;
            int size = 0;
            ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(first));
            seen.add(first);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                size++;
                // What leaves the surveyed box is somebody else's to judge.
                held |= p.getX() == lo.getX() || p.getZ() == lo.getZ() || p.getX() == hi.getX() || p.getZ() == hi.getZ() || p.getY() == lo.getY();
                BlockState s = level.getBlockState(p);
                for (Direction d : Direction.values()) {
                    BlockPos q = p.relative(d);
                    BlockState t = level.getBlockState(q);
                    if (!held && support.test(q)) {
                        held = true;
                    }
                    if (within(q) && !seen.contains(q) && member.test(t) && touch(p, s, q, t, d)) {
                        seen.add(q);
                        queue.add(q);
                    }
                }
            }
            if (!held) {
                out.add(new Flaw(kind, first, name(level.getBlockState(first)) + (size > 1 ? " and " + (size - 1) + " more" : "")));
            }
        }
        return out;
    }

    private boolean touch(BlockPos p, BlockState s, BlockPos q, BlockState t, Direction d) {
        if (hangs(s) || hangs(t)) {
            return true;
        }
        for (AABB a : s.getShape(level, p).toAabbs()) {
            for (AABB b : t.getShape(level, q).toAabbs()) {
                AABB m = b.move(d.getUnitVec3());
                if (a.inflate(EPS).intersects(m) && meets(a, m, d.getAxis())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether two boxes share a patch of surface across an axis, not merely a line. */
    private static boolean meets(AABB a, AABB b, Direction.Axis across) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis != across && Math.min(a.max(axis), b.max(axis)) - Math.max(a.min(axis), b.min(axis)) < 0.03) {
                return false;
            }
        }
        return true;
    }

    /** Small things whose own rules say what holds them; {@link #restless} checks those. */
    private static boolean hangs(BlockState s) {
        String n = name(s);
        // Crops stand in farmland, which is a little lower than a block.
        return s.getBlock() instanceof CropBlock || n.contains("lantern") || n.contains("bell") || n.contains("torch") || n.contains("chain") || n.contains("vine") || n.contains("lichen")
                || n.contains("hanging") || n.contains("bee_nest") || n.contains("flower") || n.contains("grass") || n.contains("fern");
    }

    // ---- things that would break or change when touched

    /** Blocks that would drop, or look different, as soon as something beside them changes. */
    List<Flaw> restless() {
        List<Flaw> out = new ArrayList<>();
        for (BlockPos at : BlockPos.betweenClosed(lo, hi)) {
            BlockState s = level.getBlockState(at);
            if (!matter(s)) {
                continue;
            }
            BlockPos p = at.immutable();
            if (!s.canSurvive(level, p)) {
                out.add(new Flaw("cannot stay", p, name(s)));
                continue;
            }
            // Two giant mushrooms that grow into each other keep the skins they were drawn with, as in any Minecraft world.
            if (s.getBlock() instanceof LeavesBlock || s.getBlock() instanceof HugeMushroomBlock || s.is(Blocks.GRASS_BLOCK)) {
                continue;
            }
            BlockState then = Block.updateFromNeighbourShapes(s, level, p);
            if (then != s) {
                out.add(new Flaw("would change", p, name(s) + " to " + name(then)));
            }
        }
        return out;
    }

    // ---- where a body can go

    private List<AABB> solid(BlockPos p) {
        return solids.computeIfAbsent(p, q -> {
            BlockState s = level.getBlockState(q);
            // Doors, gates and hatches open.
            if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock || isHatch(q)) {
                return List.of();
            }
            return s.getCollisionShape(level, q).toAabbs().stream().map(b -> b.move(q)).toList();
        });
    }

    private boolean fits(double x, double y, double z) {
        AABB body = new AABB(x - HALF, y, z - HALF, x + HALF, y + TALL, z + HALF).deflate(EPS);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY - 1, body.minZ), BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
            for (AABB b : solid(p.immutable())) {
                if (b.intersects(body)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Highest surface under a body that is no higher than {@code top} and no lower than {@code bottom}; NaN if there is none. */
    private double support(double x, double top, double z, double bottom) {
        double best = Double.NaN;
        AABB under = new AABB(x - HALF, bottom, z - HALF, x + HALF, top, z + HALF).deflate(EPS);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(under.minX, bottom - 1.6, under.minZ), BlockPos.containing(under.maxX, top, under.maxZ))) {
            for (AABB b : solid(p.immutable())) {
                if (b.maxX > under.minX && b.minX < under.maxX && b.maxZ > under.minZ && b.minZ < under.maxZ
                        && b.maxY <= top + EPS && b.maxY >= bottom - EPS && !(b.maxY <= best)) {
                    best = b.maxY;
                }
            }
        }
        return best;
    }

    private boolean climbs(double x, double y, double z) {
        BlockPos p = BlockPos.containing(x, y + EPS, z);
        return level.getBlockState(p).is(BlockTags.CLIMBABLE) || isHatch(p);
    }

    /** A trapdoor over a ladder, which one climbs through once it is open. */
    private boolean isHatch(BlockPos p) {
        return level.getBlockState(p).is(BlockTags.WOODEN_TRAPDOORS) && level.getBlockState(p.below()).is(Blocks.LADDER);
    }

    private static Feet feet(double x, double y, double z) {
        return new Feet((int) Math.round(x * GRID), (int) Math.round(y * 16), (int) Math.round(z * GRID));
    }

    /**
     * Every cell a body can get to on foot and by ladder.
     *
     * @param from where it sets out
     * @param rise how high it can step up
     * @return cells its feet have been in
     */
    Set<BlockPos> walk(List<BlockPos> from, double rise) {
        Set<Feet> seen = new HashSet<>();
        ArrayDeque<Feet> queue = new ArrayDeque<>();
        Set<BlockPos> cells = new HashSet<>();
        for (BlockPos p : from) {
            double y = support(p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, p.getY() - 2.0);
            if (!Double.isNaN(y) && fits(p.getX() + 0.5, y, p.getZ() + 0.5)) {
                Feet f = feet(p.getX() + 0.5, y, p.getZ() + 0.5);
                if (seen.add(f)) {
                    queue.add(f);
                }
            }
        }
        while (!queue.isEmpty()) {
            Feet f = queue.poll();
            double x = (double) f.x / GRID;
            double y = f.y / 16.0;
            double z = (double) f.z / GRID;
            // Feet sink a little into mud, and still count as standing on it.
            BlockPos cell = BlockPos.containing(x, y + 0.13, z);
            cells.add(cell);
            boolean climbing = climbs(x, y, z);
            List<Feet> next = new ArrayList<>();
            if (climbing) {
                for (double dy : new double[] {0.25, -0.25}) {
                    if (fits(x, y + dy, z)) {
                        next.add(feet(x, y + dy, z));
                    }
                }
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                double nx = x + d.getStepX() / (double) GRID;
                double nz = z + d.getStepZ() / (double) GRID;
                if (nx < lo.getX() + HALF || nz < lo.getZ() + HALF || nx > hi.getX() + 1 - HALF || nz > hi.getZ() + 1 - HALF) {
                    continue;
                }
                if (fits(nx, y, nz)) {
                    double floor = climbs(nx, y, nz) ? y : support(nx, y, nz, y - 3.1);
                    if (!Double.isNaN(floor)) {
                        next.add(feet(nx, floor, nz));
                    }
                } else {
                    double top = support(nx, y + rise, nz, y + 0.01);
                    if (!Double.isNaN(top) && fits(x, top, z) && fits(nx, top, nz)) {
                        next.add(feet(nx, top, nz));
                    }
                }
            }
            for (Feet n : next) {
                if (seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return cells;
    }

    /** Whether somebody could stand in the middle of a cell. */
    boolean standable(BlockPos p) {
        double y = support(p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, p.getY() - 0.13);
        return !Double.isNaN(y) && fits(p.getX() + 0.5, y, p.getZ() + 0.5);
    }

    /** Ladders that lead nowhere: nobody who has been on one can stand beside or above its top. */
    List<Flaw> deadLadders(Set<BlockPos> reached) {
        List<Flaw> out = new ArrayList<>();
        for (BlockPos at : BlockPos.betweenClosed(lo, hi)) {
            BlockState s = level.getBlockState(at);
            if (!s.is(Blocks.LADDER) || level.getBlockState(at.above()).is(s.getBlock())) {
                continue;
            }
            BlockPos p = at.immutable();
            boolean off = reached.contains(p) && BlockPos.betweenClosedStream(p.offset(-1, 0, -1), p.offset(1, isHatch(p.above()) ? 2 : 1, 1))
                    .anyMatch(q -> !level.getBlockState(q).is(BlockTags.CLIMBABLE) && reached.contains(q) && standable(q));
            if (!off) {
                out.add(new Flaw("dead ladder", p, reached.contains(p) ? "no way off" : "no way up"));
            }
        }
        return out;
    }

    /** Whether a block is one half of something whose other half is missing. */
    List<Flaw> halves() {
        List<Flaw> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) {
            BlockState s = level.getBlockState(p);
            BlockPos other = s.getBlock() instanceof DoorBlock || s.getBlock() instanceof DoublePlantBlock
                    ? s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF)
                    == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? p.above() : p.below()
                    : s.getBlock() instanceof BedBlock ? p.relative(BedBlock.getConnectedDirection(s)) : null;
            if (other != null && !level.getBlockState(other).is(s.getBlock())) {
                out.add(new Flaw("half missing", p.immutable(), name(s)));
            }
        }
        return out;
    }
}
