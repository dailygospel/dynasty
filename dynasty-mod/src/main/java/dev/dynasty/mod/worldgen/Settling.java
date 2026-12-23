package dev.dynasty.mod.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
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
 * next, and vines and flowers that lost their hold to something built or grown later are gone before anybody sees them.
 */
final class Settling {
    private Settling() {
    }

    static void mark(WorldGenLevel level, ChunkAccess chunk) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 256; i++) {
            int x = chunk.getPos().getMinBlockX() + (i & 15);
            int z = chunk.getPos().getMinBlockZ() + (i >> 4);
            int ground = LiveLand.chunk(x >> 4, z >> 4).ground(i);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
            top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1);
            // Downwards, because a vine hangs from the one above it.
            for (int y = top; y >= ground - 1; y--) {
                BlockState s = chunk.getBlockState(at.set(x, y, z));
                if (!s.isAir() && looksAround(s)) {
                    chunk.markPosForPostProcessing(at);
                }
            }
        }
    }

    private static boolean looksAround(BlockState s) {
        return s.getBlock() instanceof CrossCollisionBlock || s.getBlock() instanceof WallBlock || s.getBlock() instanceof StairBlock
                || s.getBlock() instanceof VineBlock || s.getBlock() instanceof VegetationBlock;
    }
}
