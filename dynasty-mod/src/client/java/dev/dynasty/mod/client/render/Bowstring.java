package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.DynastyItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The string of a bow and the arrow on it. Both follow the archer's fingers: whatever the arms do, the string runs from the tips
 * of the bow to the drawing hand, the arrow lies between hand and bow, and the wood bends as far as the hand has come.
 */
public final class Bowstring {
    /** Seconds into the draw at which the arrow is out of the quiver, and at which the fingers have the string. */
    private static final double TAKEN = 0.06;
    private static final double NOCKED = 0.25;
    /** One limb from the grip to its tip, as LIMB in tools/art/pixels.py: length in blocks, degrees it leans back, degrees more at full draw. */
    private static final double[][] LIMB = {{0.09, 0, 0}, {0.11, 8, 10}, {0.11, 14, 18}, {0.11, 19, 25}, {0.1, 22, 31}, {0.08, 14, 34}, {0.06, -12, 34}};
    /** Models there are of the bending wood. */
    private static final int BENDS = 12;
    private static final double HALF = tip(0)[0];
    /** Where the arrow crosses the bow, from the middle of the left fist: past its side and over the knuckles, in pixels. */
    private static final float BESIDE = 0.9F;
    private static final float ABOVE = 1.8F;
    private static final float THICK = 0.011F;
    /** Of the arrow, and from its middle to its nock, in blocks. */
    static final float ARROW = 0.85F;
    private static final float NOCK = 0.46F;
    /** Squared distance from which nobody could see a string. */
    private static final double FAR = 40 * 40;
    private static final Identifier CORD = DynastyMod.id("textures/entity/bowstring.png");

    private Bowstring() {
    }

    /**
     * What a string does.
     *
     * @param held whether the fingers of the right hand have it
     * @param arrow whether there is an arrow in that hand
     * @param sway how far a string that was let go swings out, in blocks
     */
    public record Look(boolean held, boolean arrow, float sway) {
        /** Nobody touches it. */
        public static final Look STILL = new Look(false, false, 0);
    }

    /**
     * @param seconds since the archer began to draw
     * @return what the string does
     */
    public static Look drawing(double seconds) {
        return new Look(seconds >= NOCKED, seconds >= TAKEN, 0);
    }

    /**
     * @param seconds since the arrow was let go
     * @return what the string does
     */
    public static Look loosed(double seconds) {
        return new Look(false, false, (float) (0.07 * Math.exp(-seconds * 11) * Math.cos(seconds * 75)));
    }

    /** Height and depth of the upper tip in blocks from the grip, for a pull from 0 to 1. */
    private static double[] tip(double pull) {
        double y = 0;
        double z = 0;
        for (double[] piece : LIMB) {
            double a = Math.toRadians(piece[1] + piece[2] * pull);
            y += Math.cos(a) * piece[0];
            z += Math.sin(a) * piece[0];
        }
        return new double[] {y, z};
    }

    /** How far behind the grip the middle of the string is: a string does not stretch. */
    private static double depth(double pull) {
        double[] t = tip(pull);
        return t[1] + Math.sqrt(Math.max(0, HALF * HALF - t[0] * t[0]));
    }

    /**
     * How far a bow is bent if somebody's fingers have its string.
     *
     * @param pose where the hands are
     * @return 0 to 1
     */
    public static float pull(Pose pose) {
        Vector3f hand = pose.transform(Bone.HAND_R, new Matrix4f()).transformPosition(new Vector3f());
        // Knuckles are ahead (-Y), the archer behind them.
        double back = pose.transform(Bone.HAND_L, new Matrix4f()).invert().transformPosition(hand).y / 16;
        double low = 0;
        double high = 1;
        for (int i = 0; i < 9; i++) {
            double mid = (low + high) / 2;
            if (depth(mid) < back) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return (float) (low + high) / 2;
    }

    /**
     * Draws string and arrow.
     *
     * @param who the archer
     * @param look what the string does
     * @param pose where the hands are
     * @param stack in body space, in blocks: Y up, the face towards +Z
     * @param out collector
     * @param distance squared distance to the eye
     * @param light packed light
     */
    static void submit(LivingEntity who, Look look, Pose pose, PoseStack stack, SubmitNodeCollector out, double distance, int light) {
        if (distance > FAR) {
            return;
        }
        Matrix4f bow = Bones.inBlocks(pose.transform(Bone.HAND_L, new Matrix4f()));
        Vector3f fingers = Bones.inBlocks(pose.transform(Bone.HAND_R, new Matrix4f())).getTranslation(new Vector3f());
        double[] tip = tip(look.held ? Math.round(pull(pose) * BENDS) / (double) BENDS : 0);
        Vector3f up = bow.transformPosition(new Vector3f(0, (float) tip[1], (float) tip[0]));
        Vector3f down = bow.transformPosition(new Vector3f(0, (float) tip[1], (float) -tip[0]));
        Vector3f middle = look.held ? fingers : bow.transformPosition(new Vector3f(0, (float) tip[1] + look.sway, 0));
        out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(CORD), (at, buffer) -> {
            cord(buffer, at, up, middle, light);
            cord(buffer, at, middle, down, light);
        });
        if (look.arrow) {
            Vector3f rest = bow.transformPosition(new Vector3f(0, 0, ABOVE / 16)).add(-BESIDE / 16, 0, 0);
            ItemStackRenderState arrow = new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(arrow, new ItemStack(DynastyItems.ARROW), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, who);
            stack.pushPose();
            stack.translate(fingers.x, fingers.y, fingers.z);
            stack.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), rest.sub(fingers).normalize())));
            stack.scale(ARROW, ARROW, ARROW);
            stack.translate(0, NOCK, 0);
            arrow.submit(stack, out, light, OverlayTexture.NO_OVERLAY, 0);
            stack.popPose();
        }
    }

    /** A thin square cord from one point to another. */
    private static void cord(VertexConsumer buffer, PoseStack.Pose at, Vector3f a, Vector3f b, int light) {
        Vector3f way = new Vector3f(b).sub(a).normalize();
        Vector3f side = way.cross(Math.abs(way.x) > 0.8F ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0), new Vector3f()).normalize();
        Vector3f over = new Vector3f(side).cross(way);
        for (int i = 0; i < 4; i++) {
            Vector3f n = i == 0 ? side : i == 1 ? over : i == 2 ? new Vector3f(side).negate() : new Vector3f(over).negate();
            Vector3f t = new Vector3f(way).cross(n);
            corner(buffer, at, a, n, t, -1, 0, light);
            corner(buffer, at, a, n, t, 1, 0, light);
            corner(buffer, at, b, n, t, 1, 1, light);
            corner(buffer, at, b, n, t, -1, 1, light);
        }
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose at, Vector3f p, Vector3f n, Vector3f t, int s, float v, int light) {
        buffer.addVertex(at, p.x + (n.x + t.x * s) * THICK, p.y + (n.y + t.y * s) * THICK, p.z + (n.z + t.z * s) * THICK).setColor(255, 255, 255, 255)
                .setUv(s > 0 ? 1 : 0, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, n.x, n.y, n.z);
    }
}
