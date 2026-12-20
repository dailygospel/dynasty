package dev.dynasty.mod.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * M0 spike C: a density function that flattens terrain into a plateau around a settlement site.
 *
 * <p>Data-driven: it wraps the vanilla {@code final_density} in the overworld noise settings. In M2 the site list
 * comes from the strategic {@code ContinentMap} via the bridge instead of JSON fields.
 *
 * @param input the natural terrain density
 * @param centerX site centre x
 * @param centerZ site centre z
 * @param surfaceY plateau surface height
 * @param radius fully flat radius
 * @param falloff blend width
 */
public record SettlementPlateauFunction(DensityFunction input, int centerX, int centerZ, int surfaceY, int radius,
                                        int falloff) implements DensityFunction {
    /** Codec registered as {@code dynasty:settlement_plateau}. */
    public static final MapCodec<SettlementPlateauFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("input").forGetter(SettlementPlateauFunction::input),
            Codec.INT.fieldOf("center_x").forGetter(SettlementPlateauFunction::centerX),
            Codec.INT.fieldOf("center_z").forGetter(SettlementPlateauFunction::centerZ),
            Codec.intRange(-64, 320).fieldOf("surface_y").forGetter(SettlementPlateauFunction::surfaceY),
            Codec.intRange(0, 512).fieldOf("radius").forGetter(SettlementPlateauFunction::radius),
            Codec.intRange(0, 512).fieldOf("falloff").forGetter(SettlementPlateauFunction::falloff)
    ).apply(i, SettlementPlateauFunction::new));

    @Override
    public DensitySampler compileSampler(CompileContext context) {
        return new Sampler(input.compileSampler(context), centerX, centerZ, surfaceY, radius, falloff);
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction in = rule.rewrite(input);
        return in == input ? this : new SettlementPlateauFunction(in, centerX, centerZ, surfaceY, radius, falloff);
    }

    @Override
    public Interval range() {
        return Interval.INFINITE;
    }

    @Override
    public int domainAxes() {
        return 7;
    }

    @Override
    public MapCodec<SettlementPlateauFunction> codec() {
        return CODEC;
    }

    private record Sampler(DensitySampler input, int cx, int cz, int surfaceY, int radius, int falloff)
            implements DensitySampler {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
            input.sampleVolume(context, out, volume);
            int index = 0;
            for (int x = 0; x < volume.sizeX(); x++) {
                int bx = volume.blockX(x);
                for (int z = 0; z < volume.sizeZ(); z++) {
                    int bz = volume.blockZ(z);
                    for (int y = 0; y < volume.sizeY(); y++) {
                        out.set(index, PlateauMath.blend(out.get(index), bx - cx, bz - cz, volume.blockY(y),
                                surfaceY, radius, falloff));
                        index++;
                    }
                }
            }
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return PlateauMath.blend(input.sampleValue(context, blockX, blockY, blockZ), blockX - cx, blockZ - cz,
                    blockY, surfaceY, radius, falloff);
        }
    }
}
