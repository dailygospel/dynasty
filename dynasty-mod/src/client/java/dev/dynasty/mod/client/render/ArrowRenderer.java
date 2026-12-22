package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.entity.DynastyArrow;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** An arrow in flight: the item itself, pointing where it goes. */
public final class ArrowRenderer extends EntityRenderer<DynastyArrow, ArrowRenderer.State> {
    /** Adds the item. */
    public static final class State extends ArrowRenderState {
        private final ItemStackRenderState item = new ItemStackRenderState();
    }

    private final ItemModelResolver models;

    /** @param context renderer context */
    public ArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.models = context.getItemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(DynastyArrow arrow, State state, float partial) {
        super.extractRenderState(arrow, state, partial);
        state.xRot = arrow.getXRot(partial);
        state.yRot = arrow.getYRot(partial);
        state.shake = arrow.shakeTime - partial;
        models.updateForNonLiving(state.item, new ItemStack(DynastyItems.ARROW), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, arrow);
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        stack.pushPose();
        stack.rotateDegrees(Axis.YP, state.yRot);
        stack.rotateDegrees(Axis.XP, 90 - state.xRot);
        if (state.shake > 0) {
            stack.rotateDegrees(Axis.ZP, -Mth.sin(state.shake * 3) * state.shake);
        }
        // Everything but the head sticks out of what it hit.
        stack.translate(0, -0.55F, 0);
        state.item.submit(stack, out, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        stack.popPose();
        super.submit(state, stack, out, camera);
    }
}
