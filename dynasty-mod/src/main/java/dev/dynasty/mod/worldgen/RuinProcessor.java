package dev.dynasty.mod.worldgen;

import com.mojang.serialization.MapCodec;
import dev.dynasty.mod.block.DynastyBlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

/**
 * A building generations after its people left. Walls stand to a height that rises and falls along their length, so
 * nothing is left hanging in the air; roofs, doors and furniture are gone; stone is cracked and mossed over.
 */
public final class RuinProcessor implements StructureProcessor {
    /** The only instance. */
    public static final RuinProcessor INSTANCE = new RuinProcessor();
    /** Codec. */
    public static final MapCodec<RuinProcessor> CODEC = MapCodec.unit(INSTANCE);

    private RuinProcessor() {
    }

    @Override
    public StructureTemplate.@Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos targetPosition,
            BlockPos referencePos, BlockPos templateRelativePos, StructureTemplate.StructureBlockInfo info,
            StructurePlaceSettings settings) {
        BlockPos pos = info.pos();
        BlockState state = info.state();
        int above = pos.getY() - referencePos.getY();
        if (state.isAir()) {
            return info;
        }
        double standing = 3.2 + 3.4 * Math.sin(pos.getX() * 0.53 + pos.getZ() * 0.31) * Math.cos(pos.getZ() * 0.47 - pos.getX() * 0.19);
        if (above >= 0 && (above > standing || !lasts(state))) {
            return new StructureTemplate.StructureBlockInfo(pos, Blocks.AIR.defaultBlockState(), null);
        }
        long h = Mth.getSeed(pos) >>> 7 & 15;
        Block worn = worn(state, h);
        if (worn == state.getBlock()) {
            return info;
        }
        return new StructureTemplate.StructureBlockInfo(pos, worn.withPropertiesOf(state), null);
    }

    /** A beam or an upper storey falls with whatever carried it: each block needs the one below. */
    @Override
    public List<StructureTemplate.StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos targetPosition, BlockPos referencePos,
            List<StructureTemplate.StructureBlockInfo> original, List<StructureTemplate.StructureBlockInfo> processed, StructurePlaceSettings settings) {
        Set<BlockPos> held = new HashSet<>();
        List<StructureTemplate.StructureBlockInfo> out = new ArrayList<>(processed);
        out.sort(Comparator.comparingInt(i -> i.pos().getY()));
        out.replaceAll(i -> {
            if (i.state().isAir()) {
                return i;
            }
            if (i.pos().getY() <= referencePos.getY() || held.contains(i.pos().below())) {
                held.add(i.pos());
                return i;
            }
            return new StructureTemplate.StructureBlockInfo(i.pos(), Blocks.AIR.defaultBlockState(), null);
        });
        return out;
    }

    /** Only masonry and heavy timber survive; a stair or slab at the top would read as a floating shelf. */
    private static boolean lasts(BlockState s) {
        if (s.getBlock() instanceof StairBlock || s.is(BlockTags.SLABS) || s.is(BlockTags.WOODEN_FENCES)) {
            return false;
        }
        return s.is(BlockTags.LOGS) || s.is(BlockTags.STONE_BRICKS) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(BlockTags.WALLS)
                || s.is(DynastyBlocks.PLASTER) || s.is(Blocks.PACKED_MUD) || s.is(Blocks.MUD_BRICKS);
    }

    private static Block worn(BlockState s, long h) {
        if (s.is(Blocks.STONE_BRICKS)) {
            return h < 6 ? Blocks.CRACKED_STONE_BRICKS : h < 11 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS;
        }
        if (s.is(Blocks.COBBLESTONE)) {
            return h < 8 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE;
        }
        if (s.is(BlockTags.PLANKS)) {
            return h < 9 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
        }
        return s.getBlock();
    }

    @Override
    public MapCodec<RuinProcessor> codec() {
        return CODEC;
    }
}
