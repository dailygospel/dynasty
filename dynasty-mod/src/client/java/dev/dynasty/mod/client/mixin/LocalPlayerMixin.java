package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.combat.OwnFight;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Why a mixin: a speed attribute would also pull at the field of view with every blow. Slowing the keys, as Minecraft does
 * for sneaking and eating, does not. And whether somebody can run is decided in here, by hunger, which DYNASTY does not have.
 */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Inject(method = "modifyInput", at = @At("RETURN"), cancellable = true)
    private void dynasty$pace(Vec2 input, CallbackInfoReturnable<Vec2> cir) {
        cir.setReturnValue(OwnFight.pace((LocalPlayer) (Object) this, cir.getReturnValue()));
    }

    @Inject(method = "isSprintingPossible", at = @At("HEAD"), cancellable = true)
    private void dynasty$breath(boolean flying, CallbackInfoReturnable<Boolean> cir) {
        if (OwnFight.isSpent((LocalPlayer) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
