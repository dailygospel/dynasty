package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.anim.PlayerPoseAnimator;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Why a mixin: Fabric API has no hook for posing the player model. Applies DYNASTY player animations after vanilla
 * posing so vanilla walk/look stays as the base layer. Covered by in-game verification (docs/verification/M0.md).
 */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void dynasty$applyPose(AvatarRenderState state, CallbackInfo ci) {
        PlayerPoseAnimator.apply(state.id, (PlayerModel) (Object) this);
    }
}
