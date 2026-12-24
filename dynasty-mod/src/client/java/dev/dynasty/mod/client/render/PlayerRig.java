package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.combat.Act;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.client.mount.Canter;
import dev.dynasty.mod.combat.WeaponItem;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** Gives Minecraft's player model joints and puts it into DYNASTY's poses. One per model; armour is a model of its own. */
public final class PlayerRig {
    /** What a player is to look like; absent when Minecraft's own animation is right. */
    public record Seen(Pose pose, boolean bow, boolean dying, Bowstring.Look string, Avatar who) {
    }

    /** How a player is dressed who has made a character; absent for everybody else, who keep their own skin. */
    record Costume(String who, int parts, LivingEntity body) {
    }

    /** Implemented by the player model through a mixin. */
    public interface Rigged {
        /** @return the rig of this model */
        PlayerRig dynasty$rig();
    }

    private static final RenderStateDataKey<Seen> SEEN = RenderStateDataKey.create(() -> "dynasty pose");
    private static final RenderStateDataKey<Costume> DRESS = RenderStateDataKey.create(() -> "dynasty dress");
    private static final RenderStateDataKey<Matrix4f> SEAT = RenderStateDataKey.create(() -> "dynasty saddle");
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
        state.setData(SEAT, Canter.carry(who, partial));
        String worn = Attire.of(who);
        state.setData(DRESS, worn.isEmpty() ? null : new Costume(worn, parts(who, o, state.ageInTicks), who));
        if (!worn.isEmpty()) {
            state.showCape = false;
        }
        if (o == null || !o.isPosed()) {
            state.setData(SEEN, null);
            return;
        }
        state.setData(SEEN, new Seen(o.pose(partial), who.getMainHandItem().getItem() instanceof WeaponItem w
                && w.weapon().type() == WeaponClass.BOW, who.isDeadOrDying(), o.string(partial), who));
        float head = state.bodyRot + state.yRot;
        state.bodyRot = o.facing(partial);
        state.yRot = Mth.wrapDegrees(head - state.bodyRot);
        // DYNASTY's own fall replaces Minecraft's tipping over.
        state.deathTime = 0;
    }

    /**
     * Carries a player along with the horse they sit on.
     *
     * @param state what is being drawn
     * @param stack where they would stand, in the axes of the world
     */
    public static void sit(AvatarRenderState state, PoseStack stack) {
        Matrix4f seat = state.getData(SEAT);
        if (seat != null) {
            stack.mulPose(seat);
        }
    }

    /**
     * Dresses a player in another look than they wear, for a picture of what they might become.
     *
     * @param who player
     * @param state what is about to be drawn
     * @param look name of the look
     */
    static void dress(Avatar who, AvatarRenderState state, String look) {
        state.setData(DRESS, new Costume(look, parts(who, null, state.ageInTicks), who));
        state.setData(SEEN, null);
        state.showCape = false;
    }

    private static int parts(LivingEntity who, @Nullable Onlooker o, float now) {
        return Likeness.parts(who.isDeadOrDying() || Likeness.blinks(now, who.getId()), o != null && o.act() == Act.STAGGER);
    }

    /**
     * @param state what is being drawn
     * @return whether the player looks like the character they made, instead of wearing a skin
     */
    public static boolean isDressed(LivingEntityRenderState state) {
        return state.getData(DRESS) != null;
    }

    /**
     * Draws the string of a player's bow, and the arrow on it.
     *
     * @param state what is being drawn
     * @param stack in the model's space
     * @param out collector
     */
    static void string(AvatarRenderState state, PoseStack stack, SubmitNodeCollector out) {
        Seen seen = state.getData(SEEN);
        if (seen == null || !seen.bow || seen.dying || state.isInvisible) {
            return;
        }
        stack.pushPose();
        Likeness.fromModel(stack);
        Bowstring.submit(seen.who, seen.string, seen.pose, stack, out, state.distanceToCameraSq, state.lightCoords);
        stack.popPose();
    }

    /**
     * Draws a player as the character they made.
     *
     * @param model the model Minecraft would have drawn, already posed
     * @param state what is being drawn
     * @param stack in the model's space
     * @param out collector
     */
    static void submit(PlayerModel model, AvatarRenderState state, PoseStack stack, SubmitNodeCollector out) {
        Costume dress = state.getData(DRESS);
        if (dress == null || state.isInvisible) {
            return;
        }
        Seen seen = state.getData(SEEN);
        Matrix4f[] bones;
        if (seen == null) {
            bones = Skeleton.of(model);
        } else {
            bones = Skeleton.of(seen.pose);
            if (!seen.dying) {
                Skeleton.look(bones, seen.pose, state.yRot, state.xRot);
            }
        }
        Cloth.of(dress.body).hang(bones, state.ageInTicks, new Vec3(state.x, state.y, state.z), state.bodyRot, state.id);
        stack.pushPose();
        Likeness.fromModel(stack);
        new Likeness(dress.who, bones, dress.parts, false).submit(stack, out, state.distanceToCameraSq, state.lightCoords,
                OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(state.hasRedOverlay && (seen == null || !seen.dying))));
        stack.popPose();
    }

    /**
     * Draws one arm of the player at this screen the way Minecraft shows an empty hand.
     *
     * @param arm the arm of Minecraft's model, already in place
     * @param right whether it is the right one
     * @param stack in the model's space
     * @param out collector
     * @param light packed light
     * @return whether it did; if not, the player has no character
     */
    public static boolean submitArm(ModelPart arm, boolean right, PoseStack stack, SubmitNodeCollector out, int light) {
        LocalPlayer me = Minecraft.getInstance().player;
        String worn = me == null ? "" : Attire.of(me);
        if (worn.isEmpty()) {
            return false;
        }
        stack.pushPose();
        Likeness.fromModel(stack);
        new Likeness(worn, Skeleton.ofArm(arm, right), PersonMesh.ALWAYS, false).submitArms(stack, out, light);
        stack.popPose();
        return true;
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
            Bones.turn(model.head, look.mul(Bones.toModel(p.facing(Bone.HEAD))));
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
