package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dynasty.mod.client.fx.Glow.Cell;
import dev.dynasty.mod.client.fx.Glow.Film;
import dev.dynasty.mod.client.fx.Glow;
import dev.dynasty.mod.client.fx.Hues;
import dev.dynasty.mod.magic.SpellBolt;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The head of a spell in flight; its tail is {@link dev.dynasty.mod.client.fx.Spectacle}'s. */
public final class BoltRenderer extends EntityRenderer<SpellBolt, BoltRenderer.State> {
    /** Adds what it is made of and where it goes. */
    public static final class State extends EntityRenderState {
        private String spell = "";
        private Vector3f way = new Vector3f(0, 0, 1);
    }

    private final Glow.Batch batch = new Glow.Batch();
    private final Glow.Batch fire = new Glow.Batch();

    /** @param context renderer context */
    public BoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SpellBolt bolt, State state, float partial) {
        super.extractRenderState(bolt, state, partial);
        state.spell = bolt.spell();
        Vec3 v = bolt.getDeltaMovement();
        if (v.lengthSqr() > 1e-6) {
            state.way = v.normalize().toVector3f();
        }
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        if (state.spell.isEmpty()) {
            return;
        }
        Hues h = Hues.of(state.spell);
        float t = state.ageInTicks;
        Vector3f here = new Vector3f();
        // It leaves the caster's own hand as a spark, or it would fill the screen.
        float near = Math.clamp((float) Math.sqrt(state.distanceToCameraSq) / 5 - 0.12F, 0.12F, 1F);
        billboard(here, near * (0.85F + 0.08F * Mth.sin(t * 1.7)), 0, camera, Cell.GLOW, 0x80000000 | h.body());
        if (h == Hues.FROST) {
            // Three crossed splinters make a spear.
            Vector3f side = perpendicular(state.way);
            Vector3f ahead = new Vector3f(state.way).mul(0.85F * near);
            for (int i = 0; i < 3; i++) {
                Vector3f right = side.rotateAxis(i * Mth.PI / 3 + t * 0.25F, state.way.x, state.way.y, state.way.z, new Vector3f()).mul(0.34F * near);
                batch.add(Cell.SHARD, here, right, ahead, 0xFF000000 | (i == 0 ? h.core() : h.body()));
            }
            billboard(new Vector3f(state.way).mul(0.6F * near), 0.42F * near, t * 0.3F, camera, Cell.STAR, 0xE0000000 | h.core());
        } else {
            // Flames that are blown backwards, crossed so that they are seen from everywhere.
            Vector3f side = perpendicular(state.way);
            Vector3f back = new Vector3f(state.way).mul(-0.62F * near);
            Vector3f mid = new Vector3f(state.way).mul(-0.3F * near);
            for (int i = 0; i < 3; i++) {
                Vector3f right = side.rotateAxis(i * Mth.PI / 3 + t * 0.35F, state.way.x, state.way.y, state.way.z, new Vector3f()).mul(0.5F * near);
                fire.add(Film.FLAME, t * 0.11F + i * 0.37F, mid, right, back, 0xF0000000 | h.body());
            }
            billboard(here, 0.24F * near, t * 0.4F, camera, Cell.EMBER, 0xFF000000 | h.core());
            billboard(here, 0.5F * near, t * 0.2F, camera, Cell.STAR, 0x90000000 | h.core());
        }
        fire.submit(Glow.FIRE, stack, out);
        batch.submit(Glow.LIGHT, stack, out);
    }

    private void billboard(Vector3f at, float size, float turn, CameraRenderState camera, Cell cell, int argb) {
        Quaternionf q = camera.orientation;
        batch.add(cell, at, new Vector3f(Mth.cos(turn) * size, Mth.sin(turn) * size, 0).rotate(q), new Vector3f(-Mth.sin(turn) * size, Mth.cos(turn) * size, 0).rotate(q), argb);
    }

    private static Vector3f perpendicular(Vector3f way) {
        Vector3f p = way.cross(Math.abs(way.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), new Vector3f());
        return p.normalize();
    }

    @Override
    protected boolean affectedByCulling(SpellBolt bolt) {
        return false;
    }
}
