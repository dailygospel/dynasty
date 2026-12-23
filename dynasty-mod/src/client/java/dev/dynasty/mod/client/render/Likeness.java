package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Optional;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/**
 * Somebody as they look at this moment, ready to be drawn.
 *
 * @param who name of the look, like {@code odo_0} or {@code commoner_4711}, see {@link Dress}
 * @param bones where all bones are, see {@link Skeleton}
 * @param parts which parts of the mesh are seen, see {@link PersonMesh}
 * @param shines whether part of it shines in the dark
 */
record Likeness(String who, Matrix4f[] bones, int parts, boolean shines) {
    private static final int BRIGHT = 0xF000F0;
    /** Squared blocks beyond which the simpler mesh does. */
    private static final double FAR = 18 * 18;
    /** Squared blocks beyond which a few blocks do. */
    private static final double AFAR = 28 * 28;

    /**
     * @param blinks eyes are shut
     * @param speaks mouth is open
     * @return parts to draw
     */
    static int parts(boolean blinks, boolean speaks) {
        return PersonMesh.ALWAYS | (blinks ? PersonMesh.BLINK : 0) | (speaks ? PersonMesh.SPEAK : 0);
    }

    /**
     * Everybody blinks now and then.
     *
     * @param now ticks
     * @param seed any number that belongs to the person
     * @return whether the eyes are shut
     */
    static boolean blinks(float now, int seed) {
        float every = 52 + Math.floorMod(seed * 31, 47);
        float t = (now + seed * 17) % every;
        return t < 2.6F || seed % 3 == 0 && t > 6 && t < 8.4F;
    }

    /**
     * Draws the body.
     *
     * @param stack in body space, counted in blocks: Y up, the face towards +Z
     * @param out collector
     * @param distance squared distance to the eye
     * @param light packed light
     * @param overlay packed overlay
     */
    void submit(PoseStack stack, SubmitNodeCollector out, double distance, int light, int overlay) {
        submit(stack, out, distance > AFAR ? Dress.Sight.AFAR : distance > FAR ? Dress.Sight.FAR : Dress.Sight.NEAR, false, light, overlay);
    }

    /** Draws nothing but the arms, for the view through one's own eyes. */
    void submitArms(PoseStack stack, SubmitNodeCollector out, int light) {
        submit(stack, out, Dress.Sight.NEAR, true, light, OverlayTexture.NO_OVERLAY);
    }

    private void submit(PoseStack stack, SubmitNodeCollector out, Dress.Sight sight, boolean arms, int light, int overlay) {
        Dress dress = Dress.of(who);
        Optional<PersonMesh> body = dress.mesh(sight);
        if (body.isEmpty()) {
            return;
        }
        PersonMesh mesh = body.get();
        out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(dress.picture(sight)),
                (pose, buffer) -> mesh.draw(bones, inPixels(pose), parts, arms, false, buffer, light, overlay));
        if (shines) {
            out.submitCustomGeometry(stack, RenderTypes.eyes(dress.glow(sight)),
                    (pose, buffer) -> mesh.draw(bones, inPixels(pose), parts, arms, true, buffer, BRIGHT, overlay));
        }
    }

    private static Matrix4f inPixels(PoseStack.Pose pose) {
        return new Matrix4f(pose.pose()).scale(1 / 16F);
    }

    /**
     * From the space of Minecraft's own models, upside down and with the origin at the neck, to body space.
     *
     * @param stack stack to move
     */
    static void fromModel(PoseStack stack) {
        stack.translate(0, Bones.NECK / 16, 0);
        stack.rotateDegrees(Axis.XP, 180);
    }
}
