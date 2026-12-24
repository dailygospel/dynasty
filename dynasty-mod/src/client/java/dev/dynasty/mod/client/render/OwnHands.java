package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.WeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.Item;

/** The player's own arms, weapon and shield in front of the camera, moved by the same clips as everybody else's. */
public final class OwnHands {
    private static final float SCALE = 0.9375F;
    /** Height of the eyes in the pose, and how far the arms are moved so that they fill the picture (see first_person.py). */
    private static final float EYES = 27.4F;
    private static final float UP = 2.6F;
    private static final float AHEAD = 2;
    private static final int RAISE = 7;

    private static PlayerModel wide;
    private static PlayerModel slim;
    private static Onlooker whose;
    private static Item held;
    private static float since = -100;

    private OwnHands() {
    }

    /**
     * Draws the hands of a fighter.
     *
     * @return whether it did; if not, Minecraft draws its own
     */
    public static boolean submit(float partial, PoseStack stack, SubmitNodeCollector out, PlayerRenderState player,
                                 FirstPersonHandsAndItemsRenderState state) {
        LocalPlayer me = Minecraft.getInstance().player;
        Fighter fighter = OwnFight.fighter();
        Onlooker self = me == null ? null : Onlookers.of(me);
        if (self == null || fighter == null || player.avatarRenderState == null || player.avatarRenderState.isInvisible) {
            return false;
        }
        Item main = me.getMainHandItem().getItem();
        float now = self.clock(partial);
        // Whoever gets up again after a defeat has a new body, whose clock starts anew.
        if (main != held || self != whose) {
            whose = self;
            held = main;
            since = now;
        }
        boolean armed = main instanceof WeaponItem;
        boolean shield = fighter.loadout().shield().isPresent();
        boolean bare = me.getMainHandItem().isEmpty() && (shield || self.act() != Act.READY);
        if (!armed && !bare) {
            // A shield beside a torch: Minecraft draws the torch, the shield waits at the side.
            if (me.getOffhandItem().getItem() instanceof ShieldItem) {
                state.handRenderSelection = FirstPersonHandsAndItemsRenderState.HandRenderSelection.RENDER_MAIN_HAND_ONLY;
            }
            return false;
        }
        Pose pose = self.firstPerson(partial);
        int light = player.avatarRenderState.lightCoords;

        stack.pushPose();
        // Heavy things lag behind a turning head.
        stack.rotateDegrees(Axis.XP, (state.viewXRot - state.xBob) * 0.12F);
        stack.rotateDegrees(Axis.YP, (state.viewYRot - state.yBob) * 0.12F);
        float raise = Math.clamp((now - since) / RAISE, 0, 1);
        float low = (1 - raise) * (1 - raise) * 14;
        stack.scale(SCALE, SCALE, SCALE);
        stack.translate(0, (UP - EYES + 24 - low) / 16, -AHEAD / 16);
        stack.scale(-1, -1, 1);
        boolean bow = armed && fighter.loadout().weapon().type() == WeaponClass.BOW;
        arms(me, self, pose, player, stack, out, light);
        if (armed) {
            item(state.mainHandRenderState, stack, out, pose, bow ? Bone.HAND_L : Bone.HAND_R, light);
            if (bow) {
                stack.pushPose();
                Likeness.fromModel(stack);
                Bowstring.submit(me, self.string(partial), pose, stack, out, 0, light);
                stack.popPose();
            }
        }
        if (!bow && self.act() != Act.CAST && (shield || !(me.getOffhandItem().getItem() instanceof ShieldItem)) && !me.getOffhandItem().isEmpty()
                && fighter.loadout().weapon().type() != WeaponClass.TWO_HANDED) {
            item(state.offHandRenderState, stack, out, pose, Bone.HAND_L, light);
        }
        Trail.ownBlade(self, partial, stack, out);
        stack.popPose();
        return true;
    }

    private static void arms(LocalPlayer me, Onlooker self, Pose pose, PlayerRenderState player,
                             PoseStack stack, SubmitNodeCollector out, int light) {
        String worn = Attire.of(me);
        if (!worn.isEmpty()) {
            stack.pushPose();
            Likeness.fromModel(stack);
            new Likeness(worn, Skeleton.of(pose), PersonMesh.ALWAYS, false).submitArms(stack, out, light);
            stack.popPose();
            return;
        }
        PlayerModel model = model(player.avatarRenderState.skin.model() == PlayerModelType.SLIM);
        ((PlayerRig.Rigged) model).dynasty$rig().arms(pose);
        model.rightSleeve.visible = player.avatarRenderState.showRightSleeve;
        model.leftSleeve.visible = player.avatarRenderState.showLeftSleeve;
        var skin = RenderTypes.entityTranslucent(player.avatarRenderState.skin.body().texturePath());
        for (ModelPart arm : new ModelPart[] {model.rightArm, model.leftArm}) {
            out.submitModelPart(arm, stack, skin, light, OverlayTexture.NO_OVERLAY, null);
        }
    }

    private static void item(ItemStackRenderState item, PoseStack stack, SubmitNodeCollector out, Pose pose, Bone hand, int light) {
        stack.pushPose();
        Bones.grip(stack, pose, hand);
        item.submit(stack, out, light, OverlayTexture.NO_OVERLAY, 0);
        stack.popPose();
    }

    private static PlayerModel model(boolean narrow) {
        var models = Minecraft.getInstance().getEntityModels();
        if (narrow) {
            slim = slim == null ? new PlayerModel(models.bakeLayer(ModelLayers.PLAYER_SLIM), true) : slim;
            return slim;
        }
        wide = wide == null ? new PlayerModel(models.bakeLayer(ModelLayers.PLAYER), false) : wide;
        return wide;
    }
}
