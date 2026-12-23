package dev.dynasty.mod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dynasty.mod.client.render.PlayerRig;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Why a mixin: only here are the player and what is to be drawn of it known at the same time, and Fabric API cannot replace
 * the empty hand in view.
 */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;"
            + "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void dynasty$notePose(Avatar who, AvatarRenderState state, float partial, CallbackInfo ci) {
        PlayerRig.extract(who, state, partial);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("HEAD"))
    private void dynasty$saddle(AvatarRenderState state, PoseStack stack, float body, float size, CallbackInfo ci) {
        PlayerRig.sit(state, stack);
    }

    @Inject(method = "submitHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart("
            + "Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;"
            + "IILnet/minecraft/client/renderer/texture/UvMapping;)V"), cancellable = true)
    private void dynasty$ownArm(PoseStack stack, SubmitNodeCollector out, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
        if (PlayerRig.submitArm(arm, arm == ((AvatarRenderer<?>) (Object) this).getModel().rightArm, stack, out, light)) {
            ci.cancel();
        }
    }
}
