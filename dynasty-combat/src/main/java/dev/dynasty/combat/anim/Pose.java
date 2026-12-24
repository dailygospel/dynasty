package dev.dynasty.combat.anim;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** How a skeleton stands at one moment: a turn per bone, and how far it has moved from its place. Mutable, to be reused. */
public final class Pose {
    private static final Bone[] BONES = Bone.values();

    private final Quaternionf[] turns = new Quaternionf[BONES.length];
    private final Vector3f[] shifts = new Vector3f[BONES.length];

    /** The rest pose: upright, arms hanging. */
    public Pose() {
        for (int i = 0; i < turns.length; i++) {
            turns[i] = new Quaternionf();
            shifts[i] = new Vector3f();
        }
    }

    /**
     * @param bone bone
     * @return its rotation relative to its parent; may be changed
     */
    public Quaternionf turn(Bone bone) {
        return turns[bone.ordinal()];
    }

    /**
     * @param bone bone
     * @return how far its pivot has moved relative to its parent, in pixels; may be changed
     */
    public Vector3f shift(Bone bone) {
        return shifts[bone.ordinal()];
    }

    /** Back to the rest pose. */
    public Pose reset() {
        for (int i = 0; i < turns.length; i++) {
            turns[i].identity();
            shifts[i].zero();
        }
        return this;
    }

    /**
     * Copies another pose.
     *
     * @param other source
     * @return this
     */
    public Pose set(Pose other) {
        for (int i = 0; i < turns.length; i++) {
            turns[i].set(other.turns[i]);
            shifts[i].set(other.shifts[i]);
        }
        return this;
    }

    /**
     * Moves towards another pose.
     *
     * @param other target
     * @param amount 0 stays, 1 arrives
     * @return this
     */
    public Pose blend(Pose other, float amount) {
        for (int i = 0; i < turns.length; i++) {
            turns[i].slerp(other.turns[i], amount);
            shifts[i].lerp(other.shifts[i], amount);
        }
        return this;
    }

    /**
     * Moves only the legs towards another pose.
     *
     * @param other target
     * @param amount 0 stays, 1 arrives
     * @return this
     */
    public Pose blendLegs(Pose other, float amount) {
        for (Bone b : BONES) {
            if (b.isLeg()) {
                turn(b).slerp(other.turn(b), amount);
            }
        }
        return this;
    }

    /**
     * Moves only the right arm towards another pose.
     *
     * @param other target
     * @param amount 0 stays, 1 arrives
     * @return this
     */
    public Pose blendRightArm(Pose other, float amount) {
        return blend(other, amount, Bone.ARM_R, Bone.FOREARM_R, Bone.HAND_R);
    }

    /**
     * Moves only the left arm towards another pose.
     *
     * @param other target
     * @param amount 0 stays, 1 arrives
     * @return this
     */
    public Pose blendLeftArm(Pose other, float amount) {
        return blend(other, amount, Bone.ARM_L, Bone.FOREARM_L, Bone.HAND_L);
    }

    private Pose blend(Pose other, float amount, Bone... which) {
        for (Bone b : which) {
            turn(b).slerp(other.turn(b), amount);
            shift(b).lerp(other.shift(b), amount);
        }
        return this;
    }

    /**
     * Leans the ribcage to follow the eyes, so that a blow lands where the fighter looks.
     *
     * @param pitchDegrees look angle, positive down
     * @return this
     */
    public Pose aim(float pitchDegrees) {
        // Half in the back, half in the arms, or steep looks would fold the fighter in two.
        float a = (float) Math.toRadians(Math.clamp(pitchDegrees, -60, 60));
        Quaternionf head = facing(Bone.HEAD);
        turn(Bone.CHEST).rotateLocalX(a * 0.5F);
        face(head);
        turn(Bone.ARM_R).rotateLocalX(a * 0.5F);
        turn(Bone.ARM_L).rotateLocalX(a * 0.5F);
        return this;
    }

    /**
     * Raises or lowers what both arms hold between them, a drawn bow, exactly as far as the eyes. An archer stands with a
     * shoulder to the target, so the trunk leans about the axis of the body and not about its own; the arms go along unchanged.
     *
     * @param pitchDegrees how far down they look
     * @return this
     */
    public Pose level(float pitchDegrees) {
        float a = (float) Math.toRadians(Math.clamp(pitchDegrees, -75, 75)) * 0.5F;
        Quaternionf head = facing(Bone.HEAD);
        for (Bone b : new Bone[] {Bone.TORSO, Bone.CHEST}) {
            Quaternionf below = facing(b.parent());
            turn(b).premul(new Quaternionf(below).conjugate().rotateX(a).mul(below));
        }
        face(head);
        return this;
    }

    /**
     * Sits down in a saddle. Hips and legs are the rider's; trunk and arms go on with what they do, turned to where the eyes
     * are.
     *
     * @param saddle how a rider sits
     * @param yawDegrees how far the eyes are turned to the right of the horse's head
     * @return this
     */
    public Pose sit(Pose saddle, float yawDegrees) {
        Quaternionf trunk = saddle.turn(Bone.HIPS).conjugate(new Quaternionf()).mul(turn(Bone.HIPS)).mul(turn(Bone.TORSO));
        turn(Bone.TORSO).set(trunk);
        for (Bone b : new Bone[] {Bone.ROOT, Bone.HIPS}) {
            turn(b).set(saddle.turn(b));
            shift(b).set(saddle.shift(b));
        }
        for (Bone b : BONES) {
            if (b.isLeg()) {
                turn(b).set(saddle.turn(b));
                shift(b).set(saddle.shift(b));
            }
        }
        float a = (float) Math.toRadians(-yawDegrees);
        Quaternionf head = facing(Bone.HEAD);
        turn(Bone.TORSO).rotateLocalY(a * 0.5F);
        turn(Bone.CHEST).rotateLocalY(a * 0.5F);
        face(head);
        return this;
    }

    /**
     * How a bone is turned against the whole body, not against the bone that carries it.
     *
     * @param bone bone
     * @return a new rotation
     */
    public Quaternionf facing(Bone bone) {
        return transform(bone, new Matrix4f()).getNormalizedRotation(new Quaternionf());
    }

    /** The head keeps its own bearing whatever the trunk has done: where it looks is added from the eyes, once. */
    private void face(Quaternionf bearing) {
        turn(Bone.HEAD).set(facing(Bone.NECK).conjugate().mul(bearing));
    }

    /**
     * Where a bone is.
     *
     * @param bone bone
     * @param out receives the transform from the bone's own space (origin at its pivot, axes as at rest) to body space
     * @return {@code out}
     */
    public Matrix4f transform(Bone bone, Matrix4f out) {
        Bone p = bone.parent();
        if (p == null) {
            out.identity();
        } else {
            transform(p, out);
            out.translate(bone.pivot().x() - p.pivot().x(), bone.pivot().y() - p.pivot().y(), 0);
        }
        return out.translate(shift(bone)).rotate(turn(bone));
    }
}
