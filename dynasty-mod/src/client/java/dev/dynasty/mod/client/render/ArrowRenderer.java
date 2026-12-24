package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.entity.DynastyArrow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** An arrow in flight: the item itself, pointing where it goes. */
public final class ArrowRenderer extends EntityRenderer<DynastyArrow, ArrowRenderer.State> {
    /** Adds the item. */
    public static final class State extends ArrowRenderState {
        private final ItemStackRenderState item = new ItemStackRenderState();
        /** From where the arrow is to where it is seen. */
        private Vec3 aside = Vec3.ZERO;
        private boolean hidden;
    }

    /** Ticks after which an arrow that left the bow has come into the line of the eye, along which it was aimed. */
    private static final float MERGES = 5;
    /** Where it leaves the bow, seen from the eye of the archer: blocks to the right and down. Archers see their own bow a little further left. */
    private static final double RIGHT = 0.17;
    private static final double OWN_RIGHT = -0.07;
    private static final double DOWN = 0.2;
    /** Squared distance at which it would only be a blur in the archer's face. */
    private static final double FACE = 1.4 * 1.4;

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
        float age = arrow.tickCount + partial;
        state.aside = Vec3.ZERO;
        state.hidden = false;
        Entity archer = arrow.getOwner();
        if (age < MERGES && archer != null) {
            boolean own = archer == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            double yaw = Math.toRadians(archer.getYRot(partial));
            double left = 1 - age / MERGES;
            double right = (own ? OWN_RIGHT : RIGHT) * left;
            state.aside = new Vec3(-Math.cos(yaw) * right, -DOWN * left, -Math.sin(yaw) * right);
            state.hidden = own && arrow.getPosition(partial).distanceToSqr(archer.getEyePosition(partial)) < FACE;
        }
        models.updateForNonLiving(state.item, new ItemStack(DynastyItems.ARROW), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, arrow);
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        if (state.hidden) {
            return;
        }
        stack.pushPose();
        stack.translate(state.aside.x, state.aside.y, state.aside.z);
        stack.rotateDegrees(Axis.YP, state.yRot);
        stack.rotateDegrees(Axis.XP, 90 - state.xRot);
        if (state.shake > 0) {
            stack.rotateDegrees(Axis.ZP, -Mth.sin(state.shake * 3) * state.shake);
        }
        // Everything but the head sticks out of what it hit.
        stack.scale(Bowstring.ARROW, Bowstring.ARROW, Bowstring.ARROW);
        stack.translate(0, -0.55F, 0);
        state.item.submit(stack, out, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        stack.popPose();
        super.submit(state, stack, out, camera);
    }
}
