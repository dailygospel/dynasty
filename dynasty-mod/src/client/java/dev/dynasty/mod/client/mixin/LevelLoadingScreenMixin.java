package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.screen.Threshold;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Why a mixin: the screen shown while a world opens is built deep inside the client and draws a map of loading chunks. */
@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin {
    @Shadow
    private float smoothedProgress;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void dynasty$drawThreshold(GuiGraphicsExtractor g, CallbackInfo info) {
        Threshold.draw(g, smoothedProgress);
        info.cancel();
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void dynasty$paintBackdrop(GuiGraphicsExtractor g, CallbackInfo info) {
        Threshold.back(g);
        info.cancel();
    }
}
