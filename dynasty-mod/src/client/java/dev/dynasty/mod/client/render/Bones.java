package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.combat.Loadout;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * Carries poses over to the axes of whatever draws them. Poses count in pixels with Y up and the face towards +Z;
 * Minecraft's models have Y down and the face towards -Z, with the origin at the neck.
 */
public final class Bones {
    private static final float NECK = 24;
    /**
     * From the fist to an item in it. Item models point up (+Y) and cut towards -Z; a weapon points out of the fist (+Z)
     * and cuts towards the knuckles (-Y).
     */
    private static final Matrix4f GRIP = new Matrix4f(-1, 0, 0, 0, 0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 1);

    private Bones() {
    }

    /**
     * @param q rotation in body space
     * @return the same in a Minecraft model
     */
    static Quaternionf toModel(Quaternionfc q) {
        return new Quaternionf(q.x(), -q.y(), -q.z(), q.w());
    }

    static void turn(ModelPart part, Quaternionfc q) {
        Vector3f a = q.getEulerAnglesZYX(new Vector3f());
        part.setRotation(a.x, a.y, a.z);
    }

    /**
     * Puts a part of a Minecraft model where a bone is.
     *
     * @param part part
     * @param pose pose
     * @param bone the bone it belongs to
     */
    static void place(ModelPart part, Pose pose, Bone bone) {
        Matrix4f m = pose.transform(bone, new Matrix4f());
        var rest = part.getInitialPose();
        Vector3f p = m.transformPosition(new Vector3f(rest.x(), NECK - rest.y(), -rest.z()).sub(bone.pivot()));
        part.setPos(p.x, NECK - p.y, -p.z);
        turn(part, toModel(m.getNormalizedRotation(new Quaternionf())));
    }

    /**
     * Moves from the origin of a Minecraft model into a fist, ready to draw an item.
     *
     * @param stack stack to move
     * @param pose pose
     * @param hand fist
     */
    static void grip(PoseStack stack, Pose pose, Bone hand) {
        Matrix4f m = pose.transform(hand, new Matrix4f());
        // To blocks, and from body space to the model's axes: Y and Z turn around.
        stack.translate(0, NECK / 16, 0);
        stack.rotateDegrees(Axis.XP, 180);
        stack.mulPose(inBlocks(m));
        stack.mulPose(GRIP);
    }

    static Matrix4f inBlocks(Matrix4f pixels) {
        Matrix4f m = new Matrix4f(pixels);
        return m.setTranslation(m.m30() / 16, m.m31() / 16, m.m32() / 16);
    }

    static Matrix4f grip() {
        return GRIP;
    }

    /**
     * @param loadout equipment
     * @return the fist that holds the weapon: a bow is held in the left and drawn with the right
     */
    static Bone weaponHand(Loadout loadout) {
        return loadout.weapon().type() == WeaponClass.BOW ? Bone.HAND_L : Bone.HAND_R;
    }
}
