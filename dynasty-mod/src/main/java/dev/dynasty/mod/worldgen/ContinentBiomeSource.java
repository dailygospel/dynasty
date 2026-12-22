package dev.dynasty.mod.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.content.Terrain;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.terrain.LandChunk;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.NoiseBiomeResolver;

/** One biome per strategic terrain, plus rivers. */
public final class ContinentBiomeSource extends BiomeSource implements NoiseBiomeResolver {
    /** Takes its biomes from the registry, so there is nothing to configure. */
    public static final MapCodec<ContinentBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryOps.<Biome, ContinentBiomeSource>retrieveGetter(Registries.BIOME)).apply(i, ContinentBiomeSource::new));

    private final Map<Terrain, Holder<Biome>> byTerrain = new EnumMap<>(Terrain.class);
    private final Holder<Biome> river;

    /** @param biomes biome registry */
    public ContinentBiomeSource(HolderGetter<Biome> biomes) {
        for (Terrain t : Terrain.values()) {
            byTerrain.put(t, biomes.getOrThrow(key(t.name().toLowerCase(Locale.ROOT))));
        }
        river = biomes.getOrThrow(key("river"));
    }

    private static ResourceKey<Biome> key(String path) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, path));
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(byTerrain.values().stream(), Stream.of(river));
    }

    @Override
    public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
        return this;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        LandChunk land = LiveLand.chunk(quartX >> 2, quartZ >> 2);
        int i = LiveLand.column((quartX << 2) + 2, (quartZ << 2) + 2);
        return land.river(i) ? river : byTerrain.get(land.terrain(i));
    }
}
