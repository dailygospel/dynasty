package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.mod.client.prefs.Pace;
import dev.dynasty.mod.entity.SiegeEngine;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Draws engines out of parts that swing, lean and turn. The meshes come from {@code tools/art/siege.py}. */
public final class SiegeEngineRenderer extends EntityRenderer<SiegeEngine, SiegeEngineRenderer.State> {
    /** What is to be drawn of it. */
    public static final class State extends EntityRenderState {
        private SiegeEngine.Kind kind = SiegeEngine.Kind.RAM;
        private float facing;
        private float raised;
        private float since;
        private double rolled;
    }

    /** Meshes are written at a third of their size. */
    private static final float LARGE = 3;
    private static final double FAR = 48 * 48;
    private static final float PIXEL = 1 / 16F;
    /** Degrees a ladder leans past the upright. */
    private static final float LEAN = 7;
    /** Ticks from one stroke of the ram to the next, and degrees its trunk swings. */
    private static final float STROKE = 64;
    private static final float SWING = 17;
    /** Degrees at which the arm of a trebuchet is drawn down, and at which it comes to rest. */
    private static final float DRAWN = -38;
    private static final float LOOSE = 96;
    private static final float THROW = 14;
    private static final float WINDING = 34;
    private static final float WOUND = 150;

    /** @param context renderer context */
    public SiegeEngineRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected AABB getBoundingBoxForCulling(SiegeEngine engine, float partial) {
        // A ladder on its way up lies far behind its own foot.
        return super.getBoundingBoxForCulling(engine, partial).inflate(engine.kind().ladder() ? engine.getBbHeight() : 7, 4, engine.kind().ladder() ? engine.getBbHeight() : 7);
    }

    @Override
    public void extractRenderState(SiegeEngine engine, State state, float partial) {
        super.extractRenderState(engine, state, partial);
        state.kind = engine.kind();
        state.facing = engine.getYRot();
        state.raised = engine.raised(partial);
        state.since = engine.since(partial);
        state.rolled = engine.rolled(partial);
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        boolean far = state.distanceToCameraSq > FAR * Pace.sight();
        stack.pushPose();
        stack.rotateDegrees(Axis.YP, -state.facing);
        switch (state.kind) {
            case RAM -> ram(state, far, stack, out);
            case LADDER_LOW, LADDER_HIGH -> ladder(state, far, stack, out);
            case TOWER_LOW, TOWER_HIGH -> tower(state, far, stack, out);
            case TREBUCHET -> trebuchet(state, far, stack, out);
            case BOULDER -> {
                stack.translate(0, 0.45F, 0);
                stack.rotateDegrees(Axis.XP, state.ageInTicks * 11);
                part("boulder", far, state, stack, out);
            }
        }
        stack.popPose();
        super.submit(state, stack, out, camera);
    }

    private static void part(String mesh, boolean far, State state, PoseStack stack, SubmitNodeCollector out) {
        stack.pushPose();
        stack.scale(LARGE, LARGE, LARGE);
        Flag.gear(mesh, "", far, state.lightCoords, stack, out);
        stack.popPose();
    }

    /** What is pushed over grass rocks a little. */
    private static void rock(State state, float much, PoseStack stack) {
        stack.rotateDegrees(Axis.ZP, much * Mth.sin((float) state.rolled * 2.3F));
        stack.rotateDegrees(Axis.XP, much * 0.7F * Mth.sin((float) state.rolled * 3.1F + 1));
    }

    private static void ram(State state, boolean far, PoseStack stack, SubmitNodeCollector out) {
        rock(state, 0.8F, stack);
        part("ram", far, state, stack, out);
        // Forward at the stroke, back in between; without anybody at the ropes it comes to rest.
        float t = state.since;
        float force = t < STROKE + 6 ? 1 : Math.max(0, 1 - (t - STROKE - 6) / 60);
        float angle = SWING * force * Mth.cos(t / STROKE * Mth.TWO_PI) + 1.2F * Mth.sin((float) state.rolled * 4);
        stack.translate(0, 58 * PIXEL, -44 * PIXEL);
        stack.rotateDegrees(Axis.XP, -angle);
        part("ram_beam", far, state, stack, out);
    }

    private static void ladder(State state, boolean far, PoseStack stack, SubmitNodeCollector out) {
        float up = ease(state.raised);
        // Carried on shoulders, foot first; then it is walked up until it leans against the stone.
        stack.translate(0, 0.95F * (1 - Math.min(1, state.raised * 6)), 0);
        stack.rotateDegrees(Axis.XP, -90 + (90 + LEAN) * up);
        part(state.kind.high() ? "ladder_high" : "ladder_low", far, state, stack, out);
    }

    private static void tower(State state, boolean far, PoseStack stack, SubmitNodeCollector out) {
        rock(state, 0.5F, stack);
        part(state.kind.high() ? "tower_high" : "tower_low", far, state, stack, out);
        float high = (state.kind.high() ? 13 : 8) + 0.05F;
        // It drops, and jumps once where it hits the parapet.
        float t = state.raised;
        float down = t < 0.72F ? t * t / 0.5184F : 1 - 0.09F * Mth.sin((t - 0.72F) / 0.28F * Mth.PI);
        stack.translate(0, high, -0.02F);
        stack.rotateDegrees(Axis.XP, 88 * down);
        part("bridge", far, state, stack, out);
    }

    private static void trebuchet(State state, boolean far, PoseStack stack, SubmitNodeCollector out) {
        part("trebuchet", far, state, stack, out);
        float t = state.since;
        float angle;
        if (t < THROW) {
            float k = t / THROW;
            angle = DRAWN + (LOOSE - DRAWN) * k * k * (1.6F - 0.6F * k);
        } else if (t < WINDING + THROW) {
            float k = (t - THROW) / WINDING;
            angle = LOOSE + 20 * Mth.sin(k * Mth.PI * 3) * (1 - k) * (1 - k);
        } else {
            float k = Math.min(1, (t - THROW - WINDING) / (WOUND - THROW - WINDING));
            // The windlass turns by jerks.
            float jerk = k >= 1 ? 1 : (Mth.floor(k * 14) + Math.min(1, (k * 14 - Mth.floor(k * 14)) * 2)) / 14;
            angle = LOOSE + (DRAWN - LOOSE) * jerk;
        }
        stack.translate(0, 88 * PIXEL, 0);
        stack.pushPose();
        stack.rotateDegrees(Axis.XP, angle);
        part("trebuchet_arm", far, state, stack, out);
        stack.popPose();
        // The weight hangs from the short end, whichever way that points.
        double a = Math.toRadians(angle);
        stack.translate(0, -Math.sin(a) * 26 * PIXEL, Math.cos(a) * 26 * PIXEL);
        part("trebuchet_weight", far, state, stack, out);
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }
}
