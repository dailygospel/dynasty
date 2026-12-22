package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.render.PlayerRig;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Why a mixin: Fabric API can add a layer to a player, but cannot leave out the skin beneath it. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void dynasty$dressed(LivingEntityRenderState state, boolean visible, boolean transparent, boolean glowing, CallbackInfoReturnable<RenderType> ci) {
        if (PlayerRig.isDressed(state)) {
            ci.setReturnValue(null);
        }
    }
}
