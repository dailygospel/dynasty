package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.hud.Wheel;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Why a mixin: no event tells how far the mouse moved before the head turns, and the spell wheel is steered by that. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow
    private double accumulatedDX;
    @Shadow
    private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void dynasty$steerWheel(double time, CallbackInfo ci) {
        if (Wheel.isOpen()) {
            Wheel.steer(accumulatedDX * 0.4, accumulatedDY * 0.4);
            ci.cancel();
        }
    }
}
