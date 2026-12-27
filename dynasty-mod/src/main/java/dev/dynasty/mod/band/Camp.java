package dev.dynasty.mod.band;

import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.worldgen.Daylight;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;

/** An outlaws' camp: a fire, logs to sit on, and lean-tos of spruce poles and thatch around it. */
public final class Camp {
    private static final int RADIUS = 10;
    /** How far a tree that stands in the way may reach; everything up to there is loaded. */
    private static final int FELLING = 15;
    /** How far the rest of such a tree is followed, along timber that is joined face to face. */
    private static final int WHOLE = 30;

    private Camp() {
    }

    /**
     * Builds a camp on whatever ground there is.
     *
     * @param level level
     * @param middle where the fire goes
     * @param random dice
     * @return where the fire stands
     */
    public static BlockPos build(ServerLevel level, BlockPos middle, RandomSource random) {
        clear(level, middle);
        // Trodden earth.
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-4, 0, -4), middle.offset(4, 0, 4))) {
            double d = Math.hypot(p.getX() - middle.getX(), p.getZ() - middle.getZ());
            BlockPos g = Footing.ground(level, p.getX(), p.getZ()).below();
            if (d < 4.3 - random.nextDouble() * 1.6 && level.getBlockState(g).is(BlockTags.SUBSTRATE_OVERWORLD)) {
                set(level, g, random.nextInt(4) == 0 ? Blocks.PODZOL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState());
            }
        }
        BlockPos fire = Footing.ground(level, middle.getX(), middle.getZ());
        set(level, fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        int turn = random.nextInt(4);
        for (int i = 0; i < 4; i++) {
            Direction out = Direction.from2DDataValue(turn + i);
            if (i == 3) {
                stores(level, fire.relative(out, 5), out, random);
            } else {
                shelter(level, fire.relative(out, 5), out);
            }
            if (i % 2 == 0) {
                seat(level, fire.relative(out, 2), out);
            }
        }
        // Poles and thatch take the shape they would have if a hand had set them.
        for (BlockPos p : BlockPos.betweenClosed(fire.offset(-8, -6, -8), fire.offset(8, 6, 8))) {
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.FENCES) || s.is(BlockTags.STAIRS)) {
                set(level, p.immutable(), Block.updateFromNeighbourShapes(s, level, p));
            }
        }
        return fire;
    }

    /**
     * Fells whatever stands within ten blocks, whole trees and nothing but trees and plants.
     *
     * @param level level
     * @param middle where room is needed
     */
    public static void clear(ServerLevel level, BlockPos middle) {
        Set<BlockPos> felled = new HashSet<>();
        List<BlockPos> gone = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-RADIUS, -1, -RADIUS), middle.offset(RADIUS, 14, RADIUS))) {
            if (Math.hypot(p.getX() - middle.getX(), p.getZ() - middle.getZ()) > RADIUS) {
                continue;
            }
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.LOGS)) {
                BlockPos log = p.immutable();
                felled.add(log);
                queue.add(log);
            } else if (!s.isAir() && (s.is(BlockTags.LEAVES) && p.getY() < middle.getY() + 7 || s.canBeReplaced() && s.getFluidState().isEmpty()
                    || s.getBlock() instanceof VegetationBlock)) {
                set(level, p.immutable(), Blocks.AIR.defaultBlockState());
                gone.add(p.immutable());
            }
        }
        // Whole trees, or trunks would hang in the air where the clearing ends.
        while (!queue.isEmpty()) {
            BlockPos log = queue.poll();
            set(level, log, Blocks.AIR.defaultBlockState());
            for (BlockPos q : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1))) {
                double d = Math.hypot(q.getX() - middle.getX(), q.getZ() - middle.getZ());
                if (d < (q.distManhattan(log) == 1 ? WHOLE : FELLING) && !felled.contains(q)
                        && level.getBlockState(q).is(BlockTags.LOGS)) {
                    BlockPos next = q.immutable();
                    felled.add(next);
                    queue.add(next);
                }
            }
        }
        if (!felled.isEmpty()) {
            gone.addAll(bare(level, felled));
            gone.addAll(felled);
        }
        // Vines that hung on any of it, and the other halves of tall plants.
        for (BlockPos p : gone) {
            for (Direction d : Direction.values()) {
                BlockState beside = level.getBlockState(p.relative(d));
                if (beside.getBlock() instanceof VegetationBlock && Block.updateFromNeighbourShapes(beside, level, p.relative(d)).isAir()) {
                    set(level, p.relative(d), Blocks.AIR.defaultBlockState());
                }
                for (BlockPos q = p.relative(d); level.getBlockState(q).is(Blocks.VINE) && !level.getBlockState(q).canSurvive(level, q); q = q.below()) {
                    set(level, q, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /** Takes down the leaves that have lost their tree, by the same rule as Minecraft's: at most six steps from a log. */
    private static Set<BlockPos> bare(ServerLevel level, Set<BlockPos> felled) {
        Set<BlockPos> loose = new HashSet<>();
        for (BlockPos log : felled) {
            for (BlockPos q : BlockPos.betweenClosed(log.offset(-4, -3, -4), log.offset(4, 4, 4))) {
                if (!loose.contains(q) && level.getBlockState(q).is(BlockTags.LEAVES)) {
                    loose.add(q.immutable());
                }
            }
        }
        List<BlockPos> held = new ArrayList<>();
        for (BlockPos p : loose) {
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                BlockState s = level.getBlockState(q);
                if (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) && !loose.contains(q)) {
                    held.add(p);
                    break;
                }
            }
        }
        for (int step = 0; step < 5 && !held.isEmpty(); step++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos p : held) {
                if (loose.remove(p)) {
                    for (Direction d : Direction.values()) {
                        next.add(p.relative(d));
                    }
                }
            }
            held = next;
        }
        loose.forEach(p -> set(level, p, Blocks.AIR.defaultBlockState()));
        return loose;
    }

    private static void seat(ServerLevel level, BlockPos at, Direction out) {
        BlockState log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, out.getClockWise().getAxis());
        for (int i = -1; i <= 1; i++) {
            BlockPos p = at.relative(out.getClockWise(), i);
            set(level, Footing.ground(level, p.getX(), p.getZ()), log);
        }
    }

    /** Open towards the fire, its thatch falling to the ground behind. */
    private static void shelter(ServerLevel level, BlockPos at, Direction out) {
        int y = Footing.ground(level, at.getX(), at.getZ()).getY();
        Direction side = out.getClockWise();
        BlockState thatch = DynastyBlocks.THATCH_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out.getOpposite());
        for (int i = -2; i <= 2; i++) {
            for (int depth = 0; depth <= 2; depth++) {
                BlockPos column = at.relative(side, i).relative(out, depth).atY(y);
                footing(level, column.below());
                for (int h = 0; h < 4; h++) {
                    set(level, column.above(h), Blocks.AIR.defaultBlockState());
                }
                set(level, column.above(2 - depth), thatch);
            }
            if (Math.abs(i) == 2) {
                BlockPos pole = at.relative(side, i).atY(y);
                set(level, pole, Blocks.SPRUCE_FENCE.defaultBlockState());
                set(level, pole.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
            } else {
                set(level, at.relative(side, i).relative(out).atY(y), i == 0 ? Blocks.CARPET.brown().defaultBlockState()
                        : Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, out.getAxis()));
            }
        }
    }

    private static void stores(ServerLevel level, BlockPos at, Direction out, RandomSource random) {
        Direction side = out.getClockWise();
        for (int i = -1; i <= 1; i++) {
            BlockPos p = at.relative(side, i);
            BlockPos g = Footing.ground(level, p.getX(), p.getZ());
            set(level, g, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, i == 0 ? out.getOpposite() : Direction.UP));
            if (i == 0 || random.nextBoolean()) {
                set(level, g.above(), i == 0 ? Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)
                        : Blocks.LANTERN.defaultBlockState());
            }
        }
    }

    private static void footing(ServerLevel level, BlockPos p) {
        for (BlockPos q = p; !level.getBlockState(q).isSolid() && p.getY() - q.getY() < 5; q = q.below()) {
            set(level, q, Blocks.COARSE_DIRT.defaultBlockState());
        }
    }

    private static void set(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Daylight.follow(level, p);
    }
}
