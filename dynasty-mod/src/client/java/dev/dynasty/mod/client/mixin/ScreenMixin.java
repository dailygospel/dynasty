package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.ui.Backdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Why a mixin: every vanilla menu outside a world (options, saving, loading) turns the same panorama behind it, which is
 * six pictures of a Minecraft landscape and cannot be made a flat painting by a resource pack.
 */
@Mixin(Screen.class)
abstract class ScreenMixin {
    @Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
    private void dynasty$paintBackdrop(GuiGraphicsExtractor g, CallbackInfo info) {
        Screen self = (Screen) (Object) this;
        Backdrop.draw(g, self.width, self.height);
        info.cancel();
    }
}
