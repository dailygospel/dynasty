package dev.dynasty.mod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dynasty.mod.worldgen.Joinery;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets no bough of any tree hang in the air. */
@Mixin(TreeFeature.class)
abstract class TreeFeatureMixin {
    @WrapOperation(method = "doPlace", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/feature/trunkplacers/TrunkPlacer;"
            + "placeTrunk(Lnet/minecraft/world/level/WorldGenLevel;Ljava/util/function/BiConsumer;Lnet/minecraft/util/RandomSource;I"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/levelgen/feature/TreeFeature;)Ljava/util/List;"))
    private List<FoliagePlacer.FoliageAttachment> dynasty$join(TrunkPlacer placer, WorldGenLevel level, BiConsumer<BlockPos, BlockState> setter,
            RandomSource random, int height, BlockPos origin, TreeFeature tree, Operation<List<FoliagePlacer.FoliageAttachment>> original) {
        Map<BlockPos, BlockState> timber = new LinkedHashMap<>();
        BiConsumer<BlockPos, BlockState> watched = (p, s) -> {
            setter.accept(p, s);
            if (s.is(BlockTags.LOGS)) {
                timber.put(p.immutable(), s);
            }
        };
        return Joinery.join(level, timber, setter, original.call(placer, level, watched, random, height, origin, tree));
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void dynasty$prune(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin, CallbackInfoReturnable<Boolean> placed,
            @Local(ordinal = 1) Set<BlockPos> logs, @Local(ordinal = 2) Set<BlockPos> leaves) {
        if (placed.getReturnValueZ()) {
            Joinery.prune(level, logs);
            Joinery.prune(level, leaves);
        }
    }
}
