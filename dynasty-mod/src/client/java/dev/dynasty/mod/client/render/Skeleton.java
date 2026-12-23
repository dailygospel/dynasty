package dev.dynasty.mod.client.render;

import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import java.util.Arrays;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where all bones of a body are at one moment. Every matrix leads from a point's place at rest to its place now, in body
 * space: pixels, Y up, the face towards +Z. After the bones of a {@link Pose} come those that nobody poses: three for a cape
 * and two for hair that hangs down the back, see {@link Cloth}.
 */
final class Skeleton {
    private static final Bone[] POSED = Bone.values();
    /** First of the three bones of a cape. */
    static final int CAPE = POSED.length;
    /** First of the two bones of a tail of hair. */
    static final int TAIL = CAPE + 3;
    /** All of them. */
    static final int BONES = TAIL + 2;

    private static final float[][] HUNG = {{21.4F, -3}, {16, -3.5F}, {10, -3.9F}, {26.8F, -4.6F}, {21.6F, -5}};

    private Skeleton() {
    }

    /**
     * @param pose a pose
     * @return its bones; cloth and hair hang stiffly
     */
    static Matrix4f[] of(Pose pose) {
        Matrix4f[] out = new Matrix4f[BONES];
        for (Bone b : POSED) {
            out[b.ordinal()] = pose.transform(b, new Matrix4f()).translate(-b.pivot().x(), -b.pivot().y(), 0);
        }
        return stiff(out);
    }

    /**
     * Turns the head to where the eyes look, whatever the trunk does. What the pose adds is how the head is held against the body;
     * its turn against the chest would count the lean and the swing of the shoulders a second time.
     *
     * @param bones bones to change
     * @param pose the pose they came from
     * @param yaw degrees to the right, against the body
     * @param pitch degrees down
     */
    static void look(Matrix4f[] bones, Pose pose, float yaw, float pitch) {
        Matrix4f neck = pose.transform(Bone.NECK, new Matrix4f());
        Quaternionf look = new Quaternionf().rotationYXZ((float) Math.toRadians(-yaw), (float) Math.toRadians(pitch), 0);
        Quaternionf trunk = neck.getNormalizedRotation(new Quaternionf());
        float y = Bone.HEAD.pivot().y() - Bone.NECK.pivot().y();
        bones[Bone.HEAD.ordinal()] = neck.translate(0, y, 0).translate(pose.shift(Bone.HEAD)).rotate(trunk.conjugate().mul(look).mul(pose.facing(Bone.HEAD)))
                .translate(0, -Bone.HEAD.pivot().y(), 0);
        stiff(bones);
    }

    /**
     * @param model a model that Minecraft has posed itself: riding, swimming, eating
     * @return its bones, with straight elbows and knees
     */
    static Matrix4f[] of(HumanoidModel<?> model) {
        Matrix4f[] out = new Matrix4f[BONES];
        Matrix4f body = part(model.body);
        for (Bone b : new Bone[] {Bone.ROOT, Bone.HIPS, Bone.TORSO, Bone.CHEST, Bone.NECK}) {
            out[b.ordinal()] = body;
        }
        out[Bone.HEAD.ordinal()] = part(model.head);
        limb(out, Bone.ARM_R, model.rightArm);
        limb(out, Bone.ARM_L, model.leftArm);
        limb(out, Bone.LEG_R, model.rightLeg);
        limb(out, Bone.LEG_L, model.leftLeg);
        return stiff(out);
    }

    /**
     * @param arm an arm of Minecraft's model
     * @param right whether it is the right one
     * @return bones for a picture of nothing but this arm; everything else shrinks to a point
     */
    static Matrix4f[] ofArm(ModelPart arm, boolean right) {
        Matrix4f[] out = new Matrix4f[BONES];
        Arrays.fill(out, new Matrix4f().scale(0));
        limb(out, right ? Bone.ARM_R : Bone.ARM_L, arm);
        return out;
    }

    private static void limb(Matrix4f[] out, Bone upper, ModelPart part) {
        Matrix4f m = part(part);
        for (int i = 0; i < 3; i++) {
            out[upper.ordinal() + i] = m;
        }
    }

    private static Matrix4f part(ModelPart part) {
        var rest = part.getInitialPose();
        Quaternionf q = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
        return new Matrix4f().translation(part.x, Bones.NECK - part.y, -part.z).rotate(Bones.toModel(q)).translate(-rest.x(), rest.y() - Bones.NECK, rest.z());
    }

    private static Matrix4f[] stiff(Matrix4f[] bones) {
        for (int i = CAPE; i < BONES; i++) {
            bones[i] = bones[i < TAIL ? Bone.CHEST.ordinal() : Bone.HEAD.ordinal()];
        }
        return bones;
    }

    /**
     * Hangs a bone from the one before it.
     *
     * @param bones bones to change
     * @param bone one of the cape's or the tail's
     * @param back radians it swings away from the back
     * @param side radians it swings to the left
     */
    static void swing(Matrix4f[] bones, int bone, float back, float side) {
        Matrix4f from = bone == CAPE ? bones[Bone.CHEST.ordinal()] : bone == TAIL ? bones[Bone.HEAD.ordinal()] : bones[bone - 1];
        float[] p = HUNG[bone - CAPE];
        bones[bone] = new Matrix4f(from).translate(0, p[0], p[1]).rotateX(back).rotateZ(side).translate(0, -p[0], -p[1]);
    }

    /** @return radians by which something that stands upright at rest leans forward */
    static float lean(Matrix4f bone) {
        Vector3f up = bone.transformDirection(new Vector3f(0, 1, 0));
        return up.y < 0.25F ? Float.NaN : (float) Math.atan2(up.z, up.y);
    }
}
