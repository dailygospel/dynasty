package dev.dynasty.mod.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.Music;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Why a mixin: vanilla always has a piece of its own to play, and neither a resource pack nor Fabric API can hand the
 * choice to {@link dev.dynasty.mod.client.sound.Score}, which reacts to fights and places.
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "getSituationalMusic", at = @At("HEAD"), cancellable = true)
    private void dynasty$leaveMusicToScore(CallbackInfoReturnable<Music> result) {
        result.setReturnValue(null);
    }
}
