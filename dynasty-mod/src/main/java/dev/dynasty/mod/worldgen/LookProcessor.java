package dev.dynasty.mod.worldgen;

import com.mojang.serialization.MapCodec;
import dev.dynasty.terrain.Look;
import dev.dynasty.terrain.Looks;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

/** Builds a template in the materials of a {@link Look}. Whatever stands in for a block keeps its shape and direction. */
public final class LookProcessor implements StructureProcessor {
    private static final Map<Look, LookProcessor> KNOWN = new ConcurrentHashMap<>();
    /** Codec. Looks belong to a campaign's plans and are never saved with a structure. */
    public static final MapCodec<LookProcessor> CODEC = MapCodec.unit(() -> of(Look.PLAIN));

    private final Map<Block, Block> swaps = new IdentityHashMap<>();

    private LookProcessor(Look look) {
        Looks.bundled().swaps(look).forEach((from, to) -> swaps.put(block(from), block(to)));
    }

    /**
     * @param look what to build with
     * @return the processor for it
     */
    public static LookProcessor of(Look look) {
        return KNOWN.computeIfAbsent(look, LookProcessor::new);
    }

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(name)).orElseThrow(() -> new IllegalStateException("No block " + name));
    }

    @Override
    public StructureTemplate.@Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos targetPosition,
            BlockPos referencePos, BlockPos templateRelativePos, StructureTemplate.StructureBlockInfo info,
            StructurePlaceSettings settings) {
        Block other = swaps.get(info.state().getBlock());
        return other == null ? info : new StructureTemplate.StructureBlockInfo(info.pos(), other.withPropertiesOf(info.state()), info.nbt());
    }

    @Override
    public MapCodec<LookProcessor> codec() {
        return CODEC;
    }
}
