package dev.dynasty.mod.holding;

import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.strategy.holding.Survey;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** What a surveyor makes of the blocks in a building. */
final class Fittings {
    private Fittings() {
    }

    /**
     * @param level level
     * @return its blocks, as a surveyor sees them
     */
    static Survey.Sight of(ServerLevel level) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        return new Survey.Sight() {
            @Override
            public Survey.Cell cell(int x, int y, int z) {
                BlockState s = level.getBlockState(at.set(x, y, z));
                if (s.isAir()) {
                    return Survey.Cell.OPEN;
                }
                Block b = s.getBlock();
                boolean firm = b instanceof SlabBlock || b instanceof StairBlock || !(b instanceof LeavesBlock) && s.isCollisionShapeFullBlock(level, at);
                return firm ? Survey.Cell.FIRM : Survey.Cell.OTHER;
            }

            @Override
            public String fitting(int x, int y, int z) {
                return kind(level.getBlockState(at.set(x, y, z)));
            }
        };
    }

    /**
     * @param s a block
     * @return whether it is part of the fabric of a house although it does not fill its block
     */
    static boolean isWork(BlockState s) {
        Block b = s.getBlock();
        return b instanceof SlabBlock || b instanceof StairBlock || b instanceof WallBlock || b instanceof FenceBlock;
    }

    /**
     * @param s a block
     * @return the kind of fitting it is, as {@code holdings.json} calls it; empty if it is none. Whatever is two blocks big counts once
     */
    static String kind(BlockState s) {
        return switch (s.getBlock()) {
            case BedBlock b -> s.getValue(BedBlock.PART) == BedPart.HEAD ? "bed" : "";
            case DoorBlock b -> s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? "door" : "";
            case AnvilBlock b -> "anvil";
            case AbstractFurnaceBlock b -> "furnace";
            case BarrelBlock b -> "barrel";
            case ChestBlock b -> "barrel";
            case BellBlock b -> "bell";
            case ComposterBlock b -> "composter";
            case GrindstoneBlock b -> "grindstone";
            case LecternBlock b -> "lectern";
            case LadderBlock b -> "ladder";
            case AbstractCauldronBlock b -> "cauldron";
            default -> s.is(BlockTags.WOOL) ? "cloth" : s.is(Blocks.HAY_BLOCK) ? "hay" : s.is(Blocks.WATER) ? "water"
                    : s.is(Blocks.BOOKSHELF) || s.is(Blocks.CHISELED_BOOKSHELF) ? "books"
                    : s.is(DynastyBlocks.LEY_CRYSTAL) || s.is(DynastyBlocks.LEY_SCONCE) || s.is(Blocks.AMETHYST_BLOCK) ? "ley" : "";
        };
    }
}
