package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.mod.DynastyMod;
import java.util.Optional;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

/**
 * Somebody as they look at this moment, ready to be drawn.
 *
 * @param who name of the look, like {@code smith_0}
 * @param bones where all bones are, see {@link Skeleton}
 * @param parts which parts of the mesh are seen, see {@link PersonMesh}
 * @param shines whether part of it shines in the dark
 */
record Likeness(String who, Matrix4f[] bones, int parts, boolean shines) {
    private static final int BRIGHT = 0xF000F0;
    /** Squared blocks beyond which the simpler mesh does. */
    private static final double FAR = 18 * 18;

    /**
     * @param item something is held in the right hand, or it is clenched
     * @param shield the same for the left
     * @param blinks eyes are shut
     * @param speaks mouth is open
     * @return parts to draw
     */
    static int parts(boolean item, boolean shield, boolean blinks, boolean speaks) {
        return PersonMesh.BODY | (item ? PersonMesh.FIST_R : PersonMesh.OPEN_R) | (shield ? PersonMesh.FIST_L : PersonMesh.OPEN_L)
                | (blinks ? PersonMesh.BLINK : 0) | (speaks ? PersonMesh.SPEAK : 0);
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
        submit(stack, out, distance > FAR, false, light, overlay);
    }

    /** Draws nothing but the arms, for the view through one's own eyes. */
    void submitArms(PoseStack stack, SubmitNodeCollector out, int light) {
        submit(stack, out, false, true, light, OverlayTexture.NO_OVERLAY);
    }

    private void submit(PoseStack stack, SubmitNodeCollector out, boolean far, boolean arms, int light, int overlay) {
        Optional<PersonMesh.Pair> pair = PersonMesh.of(who);
        if (pair.isEmpty()) {
            return;
        }
        PersonMesh mesh = far ? pair.get().far() : pair.get().near();
        String name = "textures/entity/" + who + (far ? "_far" : "");
        out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(id(name + ".png")),
                (pose, buffer) -> mesh.draw(bones, inPixels(pose), parts, arms, false, buffer, light, overlay));
        if (shines) {
            out.submitCustomGeometry(stack, RenderTypes.eyes(id(name + "_glow.png")),
                    (pose, buffer) -> mesh.draw(bones, inPixels(pose), parts, arms, true, buffer, BRIGHT, overlay));
        }
    }

    private static Identifier id(String path) {
        return DynastyMod.id(path);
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
