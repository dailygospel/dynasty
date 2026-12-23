package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.mod.entity.Keepsake;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

/** Something worth picking up: it hovers, turns and is lit from within. */
public final class KeepsakeRenderer extends EntityRenderer<Keepsake, KeepsakeRenderer.State> {
    /** Adds the item. */
    public static final class State extends EntityRenderState {
        private final ItemStackRenderState item = new ItemStackRenderState();
        private boolean great;
    }

    private final ItemModelResolver models;

    /** @param context renderer context */
    public KeepsakeRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.2F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Keepsake thing, State state, float partial) {
        super.extractRenderState(thing, state, partial);
        state.great = thing.topic().equals("shard");
        models.updateForNonLiving(state.item, thing.item(), ItemDisplayContext.GROUND, thing);
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        stack.pushPose();
        float k = state.great ? 2.2F : 1.25F;
        stack.translate(0, 0.12F + 0.06F * Mth.sin(state.ageInTicks * 0.09), 0);
        stack.rotateDegrees(Axis.YP, state.ageInTicks * (state.great ? 1.4F : 2.2F));
        stack.scale(k, k, k);
        state.item.submit(stack, out, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
        stack.popPose();
        super.submit(state, stack, out, camera);
    }
}
