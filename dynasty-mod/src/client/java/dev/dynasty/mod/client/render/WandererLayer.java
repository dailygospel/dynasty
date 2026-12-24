package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Draws players as the characters they made, in place of their skins. */
final class WandererLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    WandererLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer);
    }

    @Override
    public void submit(PoseStack stack, SubmitNodeCollector out, int light, AvatarRenderState state, float yaw, float pitch) {
        PlayerRig.submit(getParentModel(), state, stack, out);
        PlayerRig.string(state, stack, out);
    }
}
