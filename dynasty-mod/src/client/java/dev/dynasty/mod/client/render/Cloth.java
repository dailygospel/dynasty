package dev.dynasty.mod.client.render;

import dev.dynasty.combat.anim.Bone;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Lets a cape and long hair hang, drag behind whoever runs, and swing on when they stop. One for every body in sight. */
final class Cloth {
    private static final Map<LivingEntity, Cloth> ALL = new WeakHashMap<>();
    private static final float STEP = 0.5F;

    private final float[] back = new float[5];
    private final float[] backwards = new float[5];
    private final float[] side = new float[5];
    private final float[] sideways = new float[5];
    private Vec3 at;
    private float yaw;
    private float ahead;
    private float left;
    private float up;
    private float spin;
    private float last = Float.NaN;

    private Cloth() {
    }

    static Cloth of(LivingEntity body) {
        return ALL.computeIfAbsent(body, b -> new Cloth());
    }

    /**
     * Moves on to this moment and hangs the bones of cape and hair accordingly.
     *
     * @param bones bones to change
     * @param now ticks since the body came into view
     * @param where where it stands
     * @param facing degrees it faces
     * @param seed any number, so that not all cloth stirs alike
     */
    void hang(Matrix4f[] bones, float now, Vec3 where, float facing, int seed) {
        float chest = Skeleton.lean(bones[Bone.CHEST.ordinal()]);
        float head = Skeleton.lean(bones[Bone.HEAD.ordinal()]);
        float dt = now - last;
        if (!(dt >= 0 && dt < 10)) {
            at = where;
            yaw = facing;
            dt = 0;
            for (int i = 0; i < 5; i++) {
                back[i] = 0.06F;
                side[i] = backwards[i] = sideways[i] = 0;
            }
        }
        last = now;
        if (dt > 1e-3F) {
            Vec3 v = where.subtract(at).scale(1 / dt);
            double a = Math.toRadians(facing);
            float k = 1 - (float) Math.pow(0.5, dt);
            ahead = Mth.lerp(k, ahead, (float) Math.clamp(-Math.sin(a) * v.x + Math.cos(a) * v.z, -0.6, 0.6));
            left = Mth.lerp(k, left, (float) Math.clamp(Math.cos(a) * v.x + Math.sin(a) * v.z, -0.6, 0.6));
            up = Mth.lerp(k, up, (float) Math.clamp(v.y, -0.8, 0.8));
            spin = Mth.lerp(k, spin, Math.clamp(Mth.wrapDegrees(facing - yaw) / dt, -30, 30));
            at = where;
            yaw = facing;
        }
        float legs = Math.max(0, Math.max(leg(bones, Bone.LEG_R), leg(bones, Bone.LEG_L)));
        for (float t = dt; t > 0; t -= STEP) {
            swing(Math.min(t, STEP), now, seed);
        }
        if (!Float.isNaN(chest)) {
            float before = chest;
            for (int i = 0; i < 3; i++) {
                float hung = Math.max(back[i], legs * (0.25F + 0.3F * i));
                hung = Math.max(hung, i == 0 ? chest - 0.12F : -0.1F);
                Skeleton.swing(bones, Skeleton.CAPE + i, hung - before, i == 0 ? side[0] : side[i] - side[i - 1]);
                before = hung;
            }
        }
        if (!Float.isNaN(head)) {
            float hung = Math.max(back[3], head - 0.25F);
            Skeleton.swing(bones, Skeleton.TAIL, hung - head, side[3]);
            Skeleton.swing(bones, Skeleton.TAIL + 1, Math.max(-0.3F, back[4] - hung), side[4] - side[3]);
        }
    }

    private static float leg(Matrix4f[] bones, Bone leg) {
        float lean = Skeleton.lean(bones[leg.ordinal()]);
        return Float.isNaN(lean) ? 0 : lean;
    }

    private void swing(float dt, float now, int seed) {
        float stir = 0.045F * Mth.sin(now * 0.075F + seed) + 0.02F * Mth.sin(now * 0.21F + seed * 2);
        float drag = Math.clamp(ahead * 4.6F, -0.12F, 1.15F) + Math.max(0, -up) * 1.6F + Math.min(1, Math.abs(spin) / 24) * 0.25F;
        float aside = Math.clamp(-left * 2.4F - spin * 0.022F, -0.7F, 0.7F);
        for (int i = 0; i < 5; i++) {
            boolean top = i == 0 || i == 3;
            boolean hair = i >= 3;
            float flutter = Math.min(1, Math.abs(ahead) * 4) * 0.1F * Mth.sin(now * 0.9F - i * 1.2F + seed);
            float want = top ? 0.06F + stir + drag * (hair ? 0.7F : 0.8F) : back[i - 1] + (drag * 0.12F + flutter + stir * 0.5F);
            float wantSide = top ? aside : side[i - 1] * 1.05F;
            float pull = hair ? 0.2F : 0.16F;
            float loss = hair ? 0.24F : 0.3F;
            backwards[i] += (pull * (want - back[i]) - loss * backwards[i]) * dt;
            sideways[i] += (pull * (wantSide - side[i]) - loss * sideways[i]) * dt;
            back[i] = Math.clamp(back[i] + backwards[i] * dt, -0.6F, 1.7F);
            side[i] = Math.clamp(side[i] + sideways[i] * dt, -1, 1);
        }
    }
}
