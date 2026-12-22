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
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE,
                Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, "settlement_plateau"), SettlementPlateauFunction.CODEC);
    }
}
