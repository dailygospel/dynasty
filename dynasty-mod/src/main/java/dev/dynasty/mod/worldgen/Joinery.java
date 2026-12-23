package dev.dynasty.mod.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer.FoliageAttachment;

/**
 * Makes one piece of a tree's timber. Minecraft draws slanting boughs as logs that meet only along an edge or at a
 * corner, and leaves out whatever another block is in the way of, so parts of a tree seem to hang in the air. Here every
 * bough is joined to the trunk face to face, before the leaves grow; one that cannot be joined is taken away.
 */
public final class Joinery {
    /** Longest gap, in blocks, that is bridged. */
    private static final int REACH = 4;
    /** Sideways before upwards, so a bough leaves the trunk first and then climbs, and its joint lies below it. */
    private static final Direction[] ORDER = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN};

    private Joinery() {
    }

    /**
     * Joins the timber of a tree that has just been placed.
     *
     * @param level level
     * @param timber every log of the tree, and what it is
     * @param setter places further logs of the tree
     * @param crowns where leaves will grow
     * @return those of the crowns that still have a bough
     */
    public static List<FoliageAttachment> join(WorldGenLevel level, Map<BlockPos, BlockState> timber,
            BiConsumer<BlockPos, BlockState> setter, List<FoliageAttachment> crowns) {
        if (timber.size() < 2) {
            return crowns;
        }
        BlockPos foot = timber.keySet().stream().min(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparing(Comparator.naturalOrder())).orElseThrow();
        Set<BlockPos> whole = new LinkedHashSet<>();
        grow(whole, foot, timber);
        while (whole.size() < timber.size()) {
            List<BlockPos> joint = bridge(level, whole, timber);
            if (joint.isEmpty()) {
                break;
            }
            BlockPos far = joint.removeLast();
            BlockPos near = far;
            for (BlockPos p : joint.reversed()) {
                BlockState log = along(timber.get(far), near, p);
                setter.accept(p, log);
                timber.put(p, log);
                near = p;
            }
            grow(whole, far, timber);
        }
        if (whole.size() == timber.size()) {
            return crowns;
        }
        List<BlockPos> loose = timber.keySet().stream().filter(p -> !whole.contains(p)).toList();
        loose.forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), 19));
        loose.forEach(timber::remove);
        return crowns.stream().filter(c -> whole.stream().anyMatch(p -> p.distManhattan(c.pos()) <= 2)).toList();
    }

    /**
     * Takes away vines that a tree has cut off from what they hung on by growing into them.
     *
     * @param level level
     * @param grown blocks of the tree
     */
    public static void prune(WorldGenLevel level, Iterable<BlockPos> grown) {
        for (BlockPos p : grown) {
            BlockPos.MutableBlockPos q = p.mutable().move(Direction.DOWN);
            for (BlockState s = level.getBlockState(q); s.is(Blocks.VINE) && !s.canSurvive(level, q); s = level.getBlockState(q)) {
                level.setBlock(q, Blocks.AIR.defaultBlockState(), 19);
                q.move(Direction.DOWN);
            }
        }
    }

    /** Adds everything that touches {@code from} face to face. */
    private static void grow(Set<BlockPos> whole, BlockPos from, Map<BlockPos, BlockState> timber) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(from));
        whole.add(from);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (Direction d : ORDER) {
                BlockPos q = p.relative(d);
                if (timber.containsKey(q) && whole.add(q)) {
                    queue.add(q);
                }
            }
        }
    }

    /** The shortest way through free blocks from the tree to a loose bough; its last block is the bough's own. */
    private static List<BlockPos> bridge(WorldGenLevel level, Set<BlockPos> whole, Map<BlockPos, BlockState> timber) {
        Map<BlockPos, BlockPos> from = new HashMap<>();
        Set<BlockPos> seen = new HashSet<>(whole);
        List<BlockPos> rim = new ArrayList<>(whole);
        for (int step = 0; step <= REACH && !rim.isEmpty(); step++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos p : rim) {
                for (Direction d : ORDER) {
                    BlockPos q = p.relative(d);
                    if (!seen.add(q)) {
                        continue;
                    }
                    if (timber.containsKey(q)) {
                        List<BlockPos> way = new ArrayList<>(List.of(q));
                        for (BlockPos r = p; !whole.contains(r); r = from.get(r)) {
                            way.addFirst(r);
                        }
                        return way;
                    }
                    if (step < REACH && TreeFeature.validTreePos(level, q)) {
                        from.put(q, p);
                        next.add(q);
                    }
                }
            }
            rim = next;
        }
        return List.of();
    }

    /** The bough's own wood, its grain running the way the joint does. */
    private static BlockState along(BlockState log, BlockPos a, BlockPos b) {
        if (!log.hasProperty(RotatedPillarBlock.AXIS)) {
            return log;
        }
        Direction.Axis axis = a.getX() != b.getX() ? Direction.Axis.X : a.getZ() != b.getZ() ? Direction.Axis.Z : Direction.Axis.Y;
        return log.setValue(RotatedPillarBlock.AXIS, axis);
    }
}
