package dev.dynasty.mod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dynasty.mod.client.render.OwnHands;
import dev.dynasty.mod.client.screen.Gaze;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Why a mixin: Fabric API cannot replace the hands in view. Only a fighter's are; a map or a torch is held as ever. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void dynasty$fighter(float partial, PoseStack stack, SubmitNodeCollector out, PlayerRenderState player,
                                 FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
        // Nobody holds a blade between themselves and whoever they talk to.
        if (Gaze.share() > 0.3F || OwnHands.submit(partial, stack, out, player, state)) {
            ci.cancel();
        }
    }
}
