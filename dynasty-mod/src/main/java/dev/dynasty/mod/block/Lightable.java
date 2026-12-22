package dev.dynasty.mod.block;

import java.util.function.ToIntFunction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** A block that is dark until something wakes it. */
public class Lightable extends Block {
    /** Whether it shines. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** @param properties block properties */
    public Lightable(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    static ToIntFunction<BlockState> light(int level) {
        return s -> s.getValue(LIT) ? level : 0;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }
}
