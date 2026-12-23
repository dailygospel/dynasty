package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.hud.Orders;
import dev.dynasty.mod.client.hud.Wheel;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Why a mixin: no event tells how far the mouse moved before the head turns, and the wheels of spells
 * and orders are steered by that; nor does any tell of the mouse wheel before it changes what is in the hand.
 */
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
        } else if (Orders.isOpen()) {
            Orders.steer(accumulatedDX * 0.4, accumulatedDY * 0.4);
            ci.cancel();
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void dynasty$pickWhoIsMeant(long window, double across, double up, CallbackInfo ci) {
        if (Orders.isOpen() && up != 0) {
            Orders.scroll(up);
            ci.cancel();
        }
    }
}
