package dev.dynasty.mod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One of the twelve blocks of a vault door, three wide and four tall. */
public final class VaultSeal extends HorizontalDirectionalBlock {
    /** Which piece of the great wheel it shows, row by row from the top left. */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 11);
    private static final VoxelShape ALONG_X = Block.box(0, 0, 4, 16, 16, 12);
    private static final VoxelShape ALONG_Z = Block.box(4, 0, 0, 12, 16, 16);

    /** @param properties block properties */
    public VaultSeal(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(PART, 4));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ALONG_X : ALONG_Z;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }
}
