package dev.dynasty.mod.war;

import dev.dynasty.mod.worldgen.SettlementBuilder;
import dev.dynasty.terrain.Curtain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The stones of one side of a walled place: a gate that is shut or broken, a stretch of wall that falls layer by layer and is
 * put up again, and the moat before it, which besiegers fill with brushwood. It remembers nothing but how all of it was
 * built, and finds out what is missing by looking.
 */
final class Masonry {
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Half the width of the hole at its foot, and of what is damaged at the top. */
    private static final double HOLE = 3.4;
    private static final double RIM = 6.6;
    /** Blocks before the wall and behind it on which stones come to lie. */
    private static final int BEFORE = 5;
    private static final int BEHIND = 3;
    /** Deeper water than this nobody fills up. */
    private static final int DEEP = 5;
    /** Bundles of brushwood and mud. */
    private static final Block FASCINE = Blocks.MUDDY_MANGROVE_ROOTS;
    private static final Set<Block> RUBBLE = Set.of(Blocks.COBBLESTONE_SLAB, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.STONE_BRICK_SLAB, Blocks.CRACKED_STONE_BRICKS);
    private static final Set<Block> DOOR = Set.of(Blocks.IRON_BARS, Blocks.DARK_OAK_PLANKS, Blocks.STRIPPED_DARK_OAK_LOG);

    /** One block of the wall. @param falls how much damage it takes to bring it down @param after what is there then */
    private record Stone(BlockPos at, double falls, BlockState whole, BlockState after) {
    }

    /** One block of the gate. @param bars whether it is iron and not wood */
    private record Leaf(BlockPos at, boolean bars, double falls) {
    }

    private final ServerLevel level;
    private final Curtain curtain;
    private final List<Stone> stones = new ArrayList<>();
    private final List<Leaf> gate = new ArrayList<>();

    Masonry(ServerLevel level, Curtain curtain) {
        this.level = level;
        this.curtain = curtain;
        if (!Double.isNaN(curtain.weak())) {
            wall();
        }
        Map<BlockPos, BlockState> house = SettlementBuilder.parts(level, curtain.gate());
        int half = (int) curtain.passage();
        for (int u = -half; u <= half; u++) {
            for (int y = 0; y < curtain.headroom(); y++) {
                for (int row = 0; row < 2; row++) {
                    BlockPos at = at(u, 1 + row - curtain.out(), y);
                    // An arch is narrower at the top.
                    if (!house.containsKey(at)) {
                        gate.add(new Leaf(at, row == 0, noise(at)));
                    }
                }
            }
        }
    }

    Curtain curtain() {
        return curtain;
    }

    /** @param u along the wall, whole blocks from the middle of the gate @param v whole blocks behind the outer face @param y blocks above the ground */
    BlockPos at(int u, int v, int y) {
        return BlockPos.containing(curtain.x(u, v + 0.5), curtain.base() + y, curtain.z(u, v + 0.5));
    }

    private static double noise(BlockPos at) {
        return (Mth.getSeed(at) >>> 9 & 1023) / 1023.0;
    }

    // ---- the wall

    private void wall() {
        Map<BlockPos, BlockState> parts = new HashMap<>();
        curtain.breach().forEach(p -> parts.putAll(SettlementBuilder.parts(level, p)));
        int middle = (int) Math.round(curtain.weak());
        int top = (curtain.high() > 0 ? curtain.high() : 5) + 4;
        for (int u = middle - 8; u <= middle + 8; u++) {
            for (int v = -BEFORE; v < curtain.thick() + BEHIND; v++) {
                BlockPos foot = at(u, v, 0);
                double n = noise(foot);
                double off = Math.abs(u - curtain.weak()) + Math.sin(v * 1.3 + u * 0.4) * 0.7 + (n - 0.5) * 0.9;
                if (v < 0 || v >= curtain.thick()) {
                    // A few stones beside the way through.
                    if (Math.abs(off) > 1.7 && off < HOLE + 2.4 - 0.4 * Math.max(-v, v - curtain.thick()) && n < 0.62) {
                        stones.add(new Stone(foot, 0.55 + 0.4 * n, Blocks.AIR.defaultBlockState(), rubble(n * 1.6)));
                    }
                    continue;
                }
                double stands = off < HOLE ? 0 : off < RIM ? (off - HOLE) / (RIM - HOLE) * top : top;
                for (int y = 0; y < top; y++) {
                    BlockPos at = foot.above(y);
                    BlockState whole = parts.get(at);
                    if (whole == null || y < stands) {
                        continue;
                    }
                    double falls = 0.1 + 0.62 * (1 - y / (double) top) + 0.2 * Math.min(1, Math.max(0, off) / RIM) + 0.07 * n;
                    boolean heap = y == 0 && off > 1.5 && n < 0.55;
                    stones.add(new Stone(at, falls, whole, heap ? rubble(n * 1.8) : Blocks.AIR.defaultBlockState()));
                }
            }
        }
    }

    private static BlockState rubble(double n) {
        return n < 0.3 ? Blocks.COBBLESTONE_SLAB.defaultBlockState() : n < 0.5 ? Blocks.STONE_BRICK_SLAB.defaultBlockState() : n < 0.75 ? Blocks.COBBLESTONE.defaultBlockState()
                : n < 0.9 ? Blocks.ANDESITE.defaultBlockState() : Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
    }

    /**
     * Brings the wall into a certain state, whatever it was before.
     *
     * @param damage 0 for a whole wall, 1 for one with a way through
     * @return the blocks that have just come down
     */
    List<BlockPos> batter(double damage) {
        List<BlockPos> down = new ArrayList<>();
        List<BlockPos> up = new ArrayList<>();
        for (Stone s : stones) {
            BlockState now = level.getBlockState(s.at);
            if (damage > 0 && (damage >= 1 || damage >= s.falls)) {
                if (now != s.after && (s.whole.isAir() ? now.canBeReplaced() && level.getBlockState(s.at.below()).isSolid() : !RUBBLE.contains(now.getBlock()) || now.is(s.whole.getBlock()))) {
                    level.setBlock(s.at, s.after, QUIET);
                    if (!s.whole.isAir()) {
                        down.add(s.at);
                    }
                    // Snow, and whatever else lay on it.
                    BlockPos on = s.at.above();
                    if (!level.getBlockState(on).canSurvive(level, on)) {
                        level.setBlock(on, Blocks.AIR.defaultBlockState(), QUIET);
                    }
                }
            } else if (!now.is(s.whole.getBlock()) && (now.isAir() || now == s.after)) {
                level.setBlock(s.at, s.whole, QUIET);
                up.add(s.at);
            }
        }
        // Bars and railings reach for what is beside them.
        up.forEach(p -> level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), QUIET));
        return down;
    }

    /** Whether there is a hole one can walk through. */
    boolean isBreached() {
        long gone = stones.stream().filter(s -> !s.whole.isAir() && !level.getBlockState(s.at).is(s.whole.getBlock())).count();
        long all = stones.stream().filter(s -> !s.whole.isAir()).count();
        return all > 0 && gone >= all * 0.95;
    }

    // ---- the gate

    /** Lets down the portcullis and bars the doors behind it. */
    void shut() {
        for (Leaf l : gate) {
            BlockState now = level.getBlockState(l.at);
            if (now.isAir() || now.canBeReplaced() && now.getFluidState().isEmpty()) {
                int u = (int) Math.round(curtain.u(l.at.getX() + 0.5, l.at.getZ() + 0.5));
                BlockState put = l.bars ? Blocks.IRON_BARS.defaultBlockState() : (l.at.getY() - curtain.base()) % 3 == 1 || u == 0 ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState();
                level.setBlock(l.at, put, Block.UPDATE_CLIENTS);
            }
        }
        for (Leaf l : gate) {
            if (l.bars && level.getBlockState(l.at).is(Blocks.IRON_BARS)) {
                level.setBlock(l.at, Block.updateFromNeighbourShapes(level.getBlockState(l.at), level, l.at), QUIET);
            }
        }
    }

    /** @return whether nobody gets through */
    boolean isShut() {
        return gate.stream().anyMatch(l -> !l.bars && DOOR.contains(level.getBlockState(l.at).getBlock()));
    }

    /**
     * @param left how much of the gate still holds, 0 to 1
     * @return the blocks that have just given way
     */
    List<BlockPos> hew(double left) {
        List<BlockPos> down = new ArrayList<>();
        for (Leaf l : gate) {
            // The ram bends the bars first; the doors hold until the last stroke.
            boolean gone = left <= 0 || l.bars && l.falls * 0.8 + 0.2 > left;
            if (gone && DOOR.contains(level.getBlockState(l.at).getBlock())) {
                level.setBlock(l.at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                down.add(l.at);
            }
        }
        return down;
    }

    /** @param at a block @return whether it belongs to the gate */
    boolean isGate(BlockPos at) {
        return gate.stream().anyMatch(l -> l.at.equals(at));
    }

    /** @return the middle of the gate, where the ram meets it */
    BlockPos knocker() {
        return at(0, 1 - curtain.out(), 1);
    }

    // ---- the ground before it

    /**
     * Makes a way for something wide: trees are felled, and the moat is filled.
     *
     * @param u middle of the way along the wall
     * @param half half its width
     * @param from blocks before the wall at which it begins, negative
     * @param to blocks from the wall at which it ends, not positive
     * @param tall blocks of room it needs
     */
    void clear(double u, int half, int from, int to, int tall) {
        for (int i = -half; i <= half; i++) {
            for (int v = from; v < to; v++) {
                BlockPos foot = at((int) Math.round(u) + i, v, 0);
                for (int y = -3; y < tall; y++) {
                    BlockState s = level.getBlockState(foot.above(y));
                    if (s.getBlock() instanceof LeavesBlock || s.is(BlockTags.LOGS) || s.is(BlockTags.WOODEN_FENCES) || s.is(BlockTags.FENCE_GATES)) {
                        level.setBlock(foot.above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                int deep = 0;
                for (BlockPos p = foot.above(1); p.getY() > foot.getY() - DEEP - 3 && deep < DEEP; p = p.below()) {
                    if (level.getFluidState(p).is(FluidTags.WATER)) {
                        level.setBlock(p, FASCINE.defaultBlockState(), QUIET);
                        deep++;
                    } else if (deep > 0) {
                        break;
                    }
                }
            }
        }
    }

    /** Takes the brushwood out of the moat again. */
    void dredge(int width) {
        for (int u = -width; u <= width; u++) {
            for (int v = -18; v < 0; v++) {
                BlockPos foot = at(u, v, 0);
                for (int y = 1; y > -DEEP - 3; y--) {
                    if (level.getBlockState(foot.above(y)).is(FASCINE)) {
                        level.setBlock(foot.above(y), Blocks.WATER.defaultBlockState(), QUIET);
                    }
                }
            }
        }
    }

    /**
     * @param u middle of a way along the wall
     * @param half half its width
     * @param from blocks before the wall at which it begins, negative
     * @param ground what the ground is like
     * @return whether something on wheels could be pushed along it
     */
    boolean isLevel(double u, double half, int from, Terrain ground) {
        for (int v = from; v < -1; v += 2) {
            for (double i = -half; i <= half; i += half) {
                int x = Mth.floor(curtain.x(u + i, v));
                int z = Mth.floor(curtain.z(u + i, v));
                // Water stands a little lower than its banks, and will be filled.
                if (Math.abs(ground.height(x, z) - curtain.base()) > (v > -20 ? 2 : 4)) {
                    return false;
                }
            }
        }
        return true;
    }
}
