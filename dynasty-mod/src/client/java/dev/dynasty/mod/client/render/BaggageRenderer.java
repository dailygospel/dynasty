package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.mod.client.prefs.Pace;
import dev.dynasty.mod.entity.Baggage;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;

/** Draws what a host has put up: standards, tents, racks and pots. */
public final class BaggageRenderer extends EntityRenderer<Baggage, BaggageRenderer.State> {
    /** What is to be drawn of it. */
    public static final class State extends EntityRenderState {
        private Baggage.Kind kind = Baggage.Kind.TENT;
        private String colours = "";
        private float facing;
        private Flag.Shape flag;
    }

    /** Squared blocks beyond which the simpler mesh does. */
    private static final double FAR = 30 * 30;
    /** A planted standard is larger than one that somebody has to carry all day. */
    private static final float LARGE = 1.25F;

    /** @param context renderer context */
    public BaggageRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected AABB getBoundingBoxForCulling(Baggage thing, float partial) {
        return super.getBoundingBoxForCulling(thing, partial).inflate(2.2, 2, 2.2);
    }

    @Override
    public void extractRenderState(Baggage thing, State state, float partial) {
        super.extractRenderState(thing, state, partial);
        state.kind = thing.kind();
        state.colours = thing.colours();
        state.facing = thing.getYRot();
        state.flag = state.kind == Baggage.Kind.STANDARD ? Flag.wave(thing, state.facing, partial) : null;
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        if (!state.colours.isEmpty()) {
            boolean far = state.distanceToCameraSq > FAR * Pace.sight();
            stack.pushPose();
            stack.rotateDegrees(Axis.YP, -state.facing);
            if (state.flag != null) {
                stack.scale(LARGE, LARGE, LARGE);
                Flag.submit(state.flag, state.colours, true, far, state.lightCoords, stack, out);
            } else {
                Flag.gear(state.kind.id(), state.kind == Baggage.Kind.POT ? "" : state.colours, far, state.lightCoords, stack, out);
            }
            stack.popPose();
        }
        super.submit(state, stack, out, camera);
    }
}
