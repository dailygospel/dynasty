package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dynasty.mod.client.fx.Glow.Cell;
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
        billboard(here, 1.05F + 0.1F * Mth.sin(t * 1.7), 0, camera, Cell.GLOW, 0xB0000000 | h.body());
        if (h == Hues.FROST) {
            // Three crossed splinters make a spear.
            Vector3f side = perpendicular(state.way);
            Vector3f ahead = new Vector3f(state.way).mul(0.85F);
            for (int i = 0; i < 3; i++) {
                Vector3f right = side.rotateAxis(i * Mth.PI / 3 + t * 0.25F, state.way.x, state.way.y, state.way.z, new Vector3f()).mul(0.34F);
                batch.add(Cell.SHARD, here, right, ahead, 0xFF000000 | (i == 0 ? h.core() : h.body()));
            }
            billboard(new Vector3f(state.way).mul(0.6F), 0.42F, t * 0.3F, camera, Cell.STAR, 0xE0000000 | h.core());
        } else {
            billboard(here, 0.3F, 0, camera, Cell.EMBER, 0xFF000000 | h.core());
            for (int i = 0; i < 4; i++) {
                float a = t * 0.9F + i * Mth.HALF_PI;
                Vector3f p = perpendicular(state.way).rotateAxis(a, state.way.x, state.way.y, state.way.z).mul(0.09F).sub(new Vector3f(state.way).mul(0.12F));
                billboard(p, 0.27F, a * 1.7F, camera, Cell.values()[Cell.FLAME_1.ordinal() + i % 3], 0xD0000000 | (i % 2 == 0 ? h.core() : h.body()));
            }
            billboard(here, 0.62F, t * 0.2F, camera, Cell.STAR, 0x90000000 | h.core());
        }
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
