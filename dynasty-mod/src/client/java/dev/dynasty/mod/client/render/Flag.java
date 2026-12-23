package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dynasty.mod.DynastyMod;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * The cloth of one standard. It streams from its pole in the wind that its bearer feels, in upright strips that follow one
 * another, and hangs when there is none.
 */
final class Flag {
    /** Strips the cloth is made of. */
    static final int STRIPS = 8;
    /** Pixels along the pole at which the cloth begins and ends. */
    private static final float LOW = 34;
    private static final float HIGH = 54;
    private static final float STRIP = 3;
    private static final Map<Entity, Flag> ALL = new WeakHashMap<>();
    private static final Map<String, Identifier> PICTURES = new ConcurrentHashMap<>();
    private static final Matrix4f[] STILL = {new Matrix4f()};

    /** Where the edges of the strips are, in pixels: X, Y (how far they hang down) and Z of each. */
    record Shape(float[] edges) {
    }

    private float x = 0.1F;
    private float z;
    private float last = Float.NaN;
    private double px;
    private double pz;

    private Flag() {
    }

    /**
     * Looks at the cloth of a standard at this moment.
     *
     * @param holder what carries it
     * @param facing degrees that the space faces in which it will be drawn
     * @param partial share of the tick that has passed
     * @return its shape
     */
    static Shape wave(Entity holder, float facing, float partial) {
        return ALL.computeIfAbsent(holder, h -> new Flag()).blow(holder, facing, partial);
    }

    private Shape blow(Entity holder, float facing, float partial) {
        float now = holder.tickCount + partial;
        double hx = Mth.lerp(partial, holder.xo, holder.getX());
        double hz = Mth.lerp(partial, holder.zo, holder.getZ());
        Vector2f wind = Breeze.at((ClientLevel) holder.level(), partial);
        float dt = now - last;
        if (dt > 0 && dt < 10) {
            // Whoever runs feels the wind of it.
            wind.sub(Math.clamp((float) (hx - px) / dt, -0.6F, 0.6F), Math.clamp((float) (hz - pz) / dt, -0.6F, 0.6F));
            float k = 1 - (float) Math.pow(0.86, dt);
            x += (wind.x - x) * k;
            z += (wind.y - z) * k;
        } else if (!(dt == 0)) {
            x = wind.x;
            z = wind.y;
        }
        last = now;
        px = hx;
        pz = hz;
        float force = Mth.sqrt(x * x + z * z);
        // From the world into a space that faces somewhere else.
        double way = Math.atan2(z, x) - Math.toRadians(facing);
        float taut = Math.clamp((force - 0.03F) / 0.14F, 0, 1);
        float[] e = new float[(STRIPS + 1) * 3];
        float beat = now * (0.24F + 0.9F * Math.min(0.5F, force)) + holder.getId() * 1.7F;
        for (int i = 1; i <= STRIPS; i++) {
            float loose = i / (float) STRIPS;
            double a = way + (0.16 + 0.62 * loose) * (1.1 - 0.55 * taut) * Mth.sin(beat - i * 0.85F) + 0.12 * Mth.sin(beat * 0.37F + i * 0.4F);
            // What the wind does not carry hangs: the further from the pole, the lower.
            float drop = (1 - taut) * (0.55F + 0.4F * loose) + 0.05F;
            float out = STRIP * Mth.sqrt(1 - drop * drop);
            e[i * 3] = e[i * 3 - 3] + (float) Math.cos(a) * out;
            e[i * 3 + 1] = e[i * 3 - 2] + STRIP * drop;
            e[i * 3 + 2] = e[i * 3 - 1] + (float) Math.sin(a) * out;
        }
        return new Shape(e);
    }

    /**
     * Draws pole and cloth. The stack is at the foot of the pole, which stands along Y, in blocks.
     *
     * @param shape shape of the cloth
     * @param colours whose it is, without namespace
     * @param planted whether stones hold it
     * @param far whether it is seen from afar
     * @param light packed light
     * @param stack where
     * @param out receives it
     */
    static void submit(Shape shape, String colours, boolean planted, boolean far, int light, PoseStack stack, SubmitNodeCollector out) {
        gear("pole", "", far, light, stack, out);
        if (planted) {
            gear("foot", "", far, light, stack, out);
        }
        out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(picture("standard_" + colours)),
                (pose, buffer) -> draw(shape.edges, new Matrix4f(pose.pose()).scale(1 / 16F), buffer, light));
    }

    /** Draws something of a camp that keeps its shape. */
    static void gear(String kind, String colours, boolean far, int light, PoseStack stack, SubmitNodeCollector out) {
        PersonMesh.at("camp/" + kind).ifPresent(pair -> out.submitCustomGeometry(stack,
                RenderTypes.entityCutoutCull(picture(kind + (colours.isEmpty() ? "" : "_" + colours) + (far ? "_far" : ""))),
                (pose, buffer) -> (far ? pair.far() : pair.near()).draw(STILL, new Matrix4f(pose.pose()).scale(1 / 16F), PersonMesh.BODY, false, false, buffer, light, OverlayTexture.NO_OVERLAY)));
    }

    private static Identifier picture(String name) {
        return PICTURES.computeIfAbsent(name, n -> DynastyMod.id("textures/entity/camp/" + n + ".png"));
    }

    private static void draw(float[] e, Matrix4f to, VertexConsumer out, int light) {
        Vector3f p = new Vector3f();
        Vector3f n = new Vector3f();
        for (int i = 0; i < STRIPS; i++) {
            int a = i * 3;
            int b = a + 3;
            float dx = e[b] - e[a];
            float dz = e[b + 2] - e[a + 2];
            for (int side = 0; side < 2; side++) {
                float turn = side == 0 ? 1 : -1;
                to.transformDirection(n.set(-dz * turn, 0, dx * turn)).normalize();
                float shift = 0.03F * turn;
                for (int k = 0; k < 4; k++) {
                    // Around the strip, the other way for its other face.
                    int c = side == 0 ? k : 3 - k;
                    boolean outer = c == 1 || c == 2;
                    boolean low = c < 2;
                    int at = outer ? b : a;
                    to.transformPosition(p.set(e[at] - dz * shift, (low ? LOW : HIGH) - e[at + 1], e[at + 2] + dx * shift));
                    out.addVertex(p.x, p.y, p.z, -1, (i + (outer ? 1 : 0)) / (float) STRIPS, low ? 1 : 0, OverlayTexture.NO_OVERLAY, light, n.x, n.y, n.z);
                }
            }
        }
    }
}
