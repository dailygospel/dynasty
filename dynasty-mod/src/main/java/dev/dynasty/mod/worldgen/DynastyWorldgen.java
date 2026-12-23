package dev.dynasty.mod.worldgen;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Registers DYNASTY worldgen types. */
public final class DynastyWorldgen {
    private DynastyWorldgen() {
    }

    /** Called from the mod initializer, before registries freeze. */
    public static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, id("continent"), ContinentGenerator.CODEC);
        Registry.register(BuiltInRegistries.BIOME_SOURCE, id("continent"), ContinentBiomeSource.CODEC);
        Registry.register(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, id("wild_land"), WildLand.CODEC);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, id("ruin"), RuinProcessor.CODEC);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, id("look"), LookProcessor.CODEC);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, path);
    }
}
