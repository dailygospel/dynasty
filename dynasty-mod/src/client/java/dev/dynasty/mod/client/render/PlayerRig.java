package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.combat.WeaponItem;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Gives Minecraft's player model joints and puts it into DYNASTY's poses. One per model; armour is a model of its own. */
public final class PlayerRig {
    /** What a player is to look like; absent when Minecraft's own animation is right. */
    public record Seen(Pose pose, boolean bow, boolean dying) {
    }

    /** Implemented by the player model through a mixin. */
    public interface Rigged {
        /** @return the rig of this model */
        PlayerRig dynasty$rig();
    }

    private static final RenderStateDataKey<Seen> SEEN = RenderStateDataKey.create(() -> "dynasty pose");
    private static final float ELBOW = 5;
    private static final float KNEE = 6;
    private static final float WAIST = 7;

    private final PlayerModel model;
    private final Joint[] elbowR;
    private final Joint[] elbowL;
    private final Joint[] kneeR;
    private final Joint[] kneeL;
    private final Joint[] waist;

    /** @param model model to cut */
    public PlayerRig(PlayerModel model) {
        this.model = model;
        elbowR = new Joint[] {new Joint(model.rightArm, ELBOW), new Joint(model.rightSleeve, ELBOW)};
        elbowL = new Joint[] {new Joint(model.leftArm, ELBOW), new Joint(model.leftSleeve, ELBOW)};
        kneeR = new Joint[] {new Joint(model.rightLeg, KNEE), new Joint(model.rightPants, KNEE)};
        kneeL = new Joint[] {new Joint(model.leftLeg, KNEE), new Joint(model.leftPants, KNEE)};
        waist = new Joint[] {new Joint(model.body, WAIST), new Joint(model.jacket, WAIST)};
    }

    /**
     * Notes how a player looks at this moment.
     *
     * @param who player
     * @param state what is about to be drawn
     * @param partial share of the tick that has passed
     */
    public static void extract(Avatar who, AvatarRenderState state, float partial) {
        Onlooker o = Onlookers.of(who);
        if (o == null || !o.isPosed()) {
            state.setData(SEEN, null);
            return;
        }
        state.setData(SEEN, new Seen(o.pose(partial), who.getMainHandItem().getItem() instanceof WeaponItem w
                && w.weapon().type() == WeaponClass.BOW, who.isDeadOrDying()));
        float head = state.bodyRot + state.yRot;
        state.bodyRot = o.facing(partial);
        state.yRot = Mth.wrapDegrees(head - state.bodyRot);
        // DYNASTY's own fall replaces Minecraft's tipping over.
        state.deathTime = 0;
    }

    /** Puts the model into the pose noted earlier, or straightens the joints for Minecraft's own animation. */
    public void apply(AvatarRenderState state) {
        Seen seen = state.getData(SEEN);
        if (seen == null) {
            for (Joint[] js : new Joint[][] {elbowR, elbowL, kneeR, kneeL, waist}) {
                for (Joint j : js) {
                    j.straighten();
                }
            }
            return;
        }
        Pose p = seen.pose;
        body(p);
        arms(p);
        Bones.place(model.rightLeg, p, Bone.LEG_R);
        Bones.place(model.leftLeg, p, Bone.LEG_L);
        bend(kneeR, p, Bone.SHIN_R);
        bend(kneeL, p, Bone.SHIN_L);
        Bones.place(model.head, p, Bone.HEAD);
        if (!seen.dying) {
            // Eyes stay on the enemy whatever the shoulders do; a blow that staggers still throws the head about.
            Quaternionf look = new Quaternionf().rotationZYX(0, state.yRot * Mth.DEG_TO_RAD, state.xRot * Mth.DEG_TO_RAD);
            Bones.turn(model.head, look.mul(Bones.toModel(p.turn(Bone.HEAD))));
        }
    }

    private void body(Pose p) {
        Matrix4f chest = p.transform(Bone.CHEST, new Matrix4f());
        // The upper half is the ribcage and carries the belly, so the waist bends the other way round.
        Bones.place(model.body, p, Bone.CHEST);
        Quaternionf belly = p.transform(Bone.TORSO, new Matrix4f()).getNormalizedRotation(new Quaternionf());
        Quaternionf back = chest.getNormalizedRotation(new Quaternionf()).conjugate().mul(belly);
        for (Joint j : waist) {
            j.bend(Bones.toModel(back));
        }
    }

    /**
     * Poses only the arms, for the view through the player's own eyes.
     *
     * @param p pose
     */
    public void arms(Pose p) {
        Bones.place(model.rightArm, p, Bone.ARM_R);
        Bones.place(model.leftArm, p, Bone.ARM_L);
        bend(elbowR, p, Bone.FOREARM_R);
        bend(elbowL, p, Bone.FOREARM_L);
    }

    private static void bend(Joint[] joints, Pose p, Bone lower) {
        for (Joint j : joints) {
            j.bend(Bones.toModel(p.turn(lower)));
        }
    }

    /**
     * Moves to where an item is held.
     *
     * @param state what is being drawn
     * @param arm the arm Minecraft believes holds it
     * @param stack stack to move
     * @return whether DYNASTY poses this player; if not, nothing was moved
     */
    public static boolean toHand(AvatarRenderState state, HumanoidArm arm, PoseStack stack) {
        Seen seen = state.getData(SEEN);
        if (seen == null) {
            return false;
        }
        boolean right = arm == HumanoidArm.RIGHT;
        Bones.grip(stack, seen.pose, right != (seen.bow && arm == state.mainArm) ? Bone.HAND_R : Bone.HAND_L);
        // Minecraft now goes from the shoulder to the fist; take that back beforehand.
        Matrix4f way = new Matrix4f().rotate(Axis.XP.rotationDegrees(-90)).rotate(Axis.YP.rotationDegrees(180))
                .translate((right ? 1 : -1) / 16F, 2 / 16F, -10 / 16F);
        stack.mulPose(way.invert());
        return true;
    }
}
