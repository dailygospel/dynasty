package dev.dynasty.mod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dynasty.mod.client.render.PlayerRig;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Why a mixin: Fabric API has no hook for posing the player model or for giving it elbows. Applies DYNASTY's poses after
 * Minecraft's own; players who do not fight keep Minecraft's. Covered by the combat tour (docs/verification/M3.md).
 */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin implements PlayerRig.Rigged {
    @Unique
    private PlayerRig dynasty$rig;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void dynasty$cut(ModelPart root, boolean slim, CallbackInfo ci) {
        dynasty$rig = new PlayerRig((PlayerModel) (Object) this);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void dynasty$pose(AvatarRenderState state, CallbackInfo ci) {
        dynasty$rig.apply(state);
    }

    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;"
            + "Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"), cancellable = true)
    private void dynasty$hand(AvatarRenderState state, HumanoidArm arm, PoseStack stack, CallbackInfo ci) {
        if (PlayerRig.toHand(state, arm, stack)) {
            ci.cancel();
        }
    }

    @Override
    public PlayerRig dynasty$rig() {
        return dynasty$rig;
    }
}
