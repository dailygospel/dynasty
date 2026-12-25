package dev.dynasty.mod.worldgen;

import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.LandChunk;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Has blocks look at their neighbours once the chunks around them exist. Walls and panes of one building join those of the
 * next, vines and flowers that lost their hold to something built or grown later are gone before anybody sees them, and
 * nobody has to look for the road under the snow.
 */
final class Settling {
    private static final Set<Block> ROCKS = Set.of(Blocks.STONE, Blocks.ANDESITE, Blocks.GRANITE, Blocks.SANDSTONE, Blocks.SMOOTH_BASALT, Blocks.MOSSY_COBBLESTONE);
    /** So few that none lies more than a chunk away. */
    private static final int SCRAP = 8;

    private Settling() {
    }

    static void mark(WorldGenLevel level, ChunkAccess chunk) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        LandChunk land = LiveLand.chunk(chunk.getPos().x(), chunk.getPos().z());
        for (int i = 0; i < 256; i++) {
            int x = chunk.getPos().getMinBlockX() + (i & 15);
            int z = chunk.getPos().getMinBlockZ() + (i >> 4);
            int ground = land.ground(i);
            // Streets, courts and roads are kept swept, or a town in the mountains would have none to be seen.
            if (land.cover(i).isRoad() && chunk.getBlockState(at.set(x, ground, z)).is(Blocks.SNOW)) {
                chunk.setBlockState(at, Blocks.AIR.defaultBlockState());
            }
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
            top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1);
            for (int y = ground; y <= top; y++) {
                BlockState s = chunk.getBlockState(at.set(x, y, z));
                if (land.cover(i) == Ground.WILD && ROCKS.contains(s.getBlock()) && level.getBlockState(at.set(x, y - 1, z)).isAir()) {
                    crumble(level, chunk, new BlockPos(x, y, z), s);
                }
            }
            for (int y = ground - 1; y <= top; y++) {
                BlockState s = chunk.getBlockState(at.set(x, y, z));
                if (!s.isAir() && looksAround(s)) {
                    chunk.markPosForPostProcessing(at);
                }
            }
            // Vines hang from the one above, everything else stands on what is below.
            for (int y = top; y >= ground - 1; y--) {
                BlockState s = chunk.getBlockState(at.set(x, y, z));
                if (s.getBlock() instanceof VineBlock && !hangs(level, at, s)) {
                    chunk.setBlockState(at, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /** Whether a vine still holds on to anything. Asks the chunks themselves: the region reports every look over its edge as an error. */
    private static boolean hangs(WorldGenLevel level, BlockPos at, BlockState vine) {
        for (Direction d : Direction.values()) {
            if (d == Direction.DOWN || !vine.getValue(VineBlock.getPropertyForFace(d))) {
                continue;
            }
            BlockPos next = at.relative(d);
            BlockState above = level.getChunk(at).getBlockState(at.above());
            if (VineBlock.isAcceptableNeighbour(level.getChunk(next), next, d) || d != Direction.UP && above.is(vine.getBlock()) && above.getValue(VineBlock.getPropertyForFace(d))) {
                return true;
            }
        }
        return false;
    }

    /** Boulders are drawn as balls, and on a slope a ball may leave a stone beside it that touches nothing. */
    private static void crumble(WorldGenLevel level, ChunkAccess chunk, BlockPos from, BlockState rock) {
        Set<BlockPos> scrap = new LinkedHashSet<>(Set.of(from));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(scrap);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                BlockState s = level.getChunk(q).getBlockState(q);
                if (s.is(rock.getBlock())) {
                    if (scrap.size() == SCRAP) {
                        return;
                    }
                    if (scrap.add(q)) {
                        queue.add(q);
                    }
                } else if (s.isSolid()) {
                    return;
                }
            }
        }
        // Each chunk clears its own share; the rest falls to the neighbours, who come to the same conclusion.
        scrap.stream().filter(p -> ChunkPos.containing(p).equals(ChunkPos.containing(from)))
                .forEach(p -> {
                    chunk.setBlockState(p, Blocks.AIR.defaultBlockState());
                    if (chunk.getBlockState(p.above()).is(Blocks.SNOW)) {
                        chunk.setBlockState(p.above(), Blocks.AIR.defaultBlockState());
                    }
                });
    }

    private static boolean looksAround(BlockState s) {
        return s.getBlock() instanceof CrossCollisionBlock || s.getBlock() instanceof WallBlock || s.getBlock() instanceof StairBlock
                || s.getBlock() instanceof VegetationBlock;
    }
}
