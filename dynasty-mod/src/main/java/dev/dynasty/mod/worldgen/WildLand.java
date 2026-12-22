package dev.dynasty.mod.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.LandChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;

/**
 * Keeps plants and boulders off roads, fields and building plots.
 *
 * @param margin blocks that must also be free in each direction, so crowns do not hang over streets
 * @param verge whether kept grass beside roads and houses will do; for flowers and short grass
 * @param maxSlope steepest ground to grow on
 */
public record WildLand(int margin, boolean verge, int maxSlope) implements PlacementFilter {
    /** Codec. */
    public static final MapCodec<WildLand> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(0, 8).optionalFieldOf("margin", 0).forGetter(WildLand::margin),
            Codec.BOOL.optionalFieldOf("verge", false).forGetter(WildLand::verge),
            Codec.intRange(0, 127).optionalFieldOf("max_slope", 127).forGetter(WildLand::maxSlope)).apply(i, WildLand::new));

    @Override
    public boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos origin) {
        int x = origin.getX();
        int z = origin.getZ();
        LandChunk land = LiveLand.chunk(x >> 4, z >> 4);
        return land.slope(LiveLand.column(x, z)) <= maxSlope && free(x, z)
                && (margin == 0 || free(x - margin, z) && free(x + margin, z) && free(x, z - margin) && free(x, z + margin));
    }

    private boolean free(int x, int z) {
        Ground g = LiveLand.chunk(x >> 4, z >> 4).cover(LiveLand.column(x, z));
        return g == Ground.WILD || verge && g == Ground.VERGE;
    }

    @Override
    public MapCodec<WildLand> codec() {
        return CODEC;
    }
}
