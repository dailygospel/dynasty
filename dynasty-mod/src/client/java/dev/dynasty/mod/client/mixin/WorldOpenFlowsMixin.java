package dev.dynasty.mod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Lifecycle;
import dev.dynasty.mod.worldgen.ContinentGenerator;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.WorldStem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Why a mixin: vanilla calls every world with its own generator experimental and asks for a backup each time it is
 * opened, and Fabric API has no way to vouch for one. Only campaigns are exempt. Covered by the ResumeCampaign test.
 */
@Mixin(WorldOpenFlows.class)
abstract class WorldOpenFlowsMixin {
    @ModifyExpressionValue(method = "openWorldCheckWorldStemCompatibility", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/WorldData;worldGenSettingsLifecycle()Lcom/mojang/serialization/Lifecycle;"))
    private Lifecycle dynasty$campaignsAreStable(Lifecycle vanilla, @Local(argsOnly = true) WorldStem stem) {
        boolean campaign = stem.registries().compositeAccess().lookupOrThrow(Registries.LEVEL_STEM).stream()
                .anyMatch(s -> s.generator() instanceof ContinentGenerator);
        return campaign ? Lifecycle.stable() : vanilla;
    }
}
