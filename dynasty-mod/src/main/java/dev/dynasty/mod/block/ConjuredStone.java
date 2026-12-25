package dev.dynasty.mod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Stone that magic has raised. It stands where there was only air, crumbles when its time is over, and leaves nothing behind. */
public final class ConjuredStone extends Block {
    /** @param properties properties */
    public ConjuredStone(BlockBehaviour.Properties properties) {
        super(properties);
    }

    /**
     * @param level level
     * @param at a place that is free
     * @param ticks how long it stands
     */
    public static void raise(ServerLevel level, BlockPos at, int ticks) {
        level.setBlock(at, DynastyBlocks.CONJURED_STONE.defaultBlockState(), UPDATE_ALL);
        // The world remembers this, so that a wall does not outlast the evening on which somebody left the game beside it.
        level.scheduleTick(at, DynastyBlocks.CONJURED_STONE, ticks);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, getId(state));
        level.removeBlock(pos, false);
    }

    /** One that was forgotten all the same goes by and by. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.removeBlock(pos, false);
        }
    }
}
