package dev.dynasty.mod.client.render;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.client.hud.Overlay;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws people. GeckoLib brings the model, {@code geckolib/models/entity/<role>_<look>.geo.json}; the pose is the
 * {@link Onlooker}'s, so that everybody moves by the same clips as the player.
 */
public final class PersonRenderer extends GeoEntityRenderer<HumanoidNpc, LivingEntityRenderState> {
    private record Figure(String model, float size, Pose pose, float yaw, float pitch, float sunk, ItemStackRenderState main, Bone mainHand,
                          ItemStackRenderState off) {
    }

    private static final DataTicket<Figure> FIGURE = DataTicket.create("dynasty_figure", Figure.class);
    private static final Bone[] BONES = Bone.values();
    /** Bones that close an elbow or a knee: name, and the bone they turn halfway with. */
    private static final Object[][] RINGS = {{"elbow_r", Bone.FOREARM_R}, {"elbow_l", Bone.FOREARM_L}, {"knee_r", Bone.SHIN_R},
            {"knee_l", Bone.SHIN_L}, {"waist", Bone.CHEST}};

    /** Those whose textures have a part that shines in the dark, {@code <role>_<look>_glowmask.png}. */
    private static final Set<String> GLOWING = Set.of("drowned_acolyte", "drowned_sentinel", "prelate", "warden");

    private static final class Model extends GeoModel<HumanoidNpc> {
        @Override
        public Identifier getModelResource(GeoRenderState state) {
            return DynastyMod.id("entity/" + state.getGeckolibData(FIGURE).model);
        }

        @Override
        public Identifier getTextureResource(GeoRenderState state) {
            return DynastyMod.id("textures/entity/" + state.getGeckolibData(FIGURE).model + ".png");
        }

        @Override
        public Identifier getAnimationResource(HumanoidNpc person) {
            return DynastyMod.id("entity/person");
        }
    }

    private static final float SINKS = 8;

    private final String role;

    /**
     * @param context renderer context
     * @param role whom it draws
     */
    public PersonRenderer(EntityRendererProvider.Context context, String role) {
        super(context, new Model());
        this.role = role;
        shadowRadius = 0.45F;
        if (GLOWING.contains(role)) {
            withRenderLayer(new AutoGlowingGeoLayer<>(this));
        }
    }

    /** Names are shown beside the crosshair, not above heads. */
    @Override
    public boolean shouldShowName(HumanoidNpc person, double distance) {
        return false;
    }

    /** Whoever stands between the eyes and the one who is speaking steps out of the picture. */
    @Override
    public boolean shouldRender(HumanoidNpc person, Frustum seen, double x, double y, double z, float partial) {
        Entity partner = TalkScreen.partner(Minecraft.getInstance());
        if (partner != null && partner != person) {
            Vec3 eye = new Vec3(x, y, z);
            Vec3 to = partner.getEyePosition().subtract(eye);
            Vec3 at = person.getEyePosition().subtract(eye);
            double along = at.dot(to.normalize());
            if (at.length() < 1.3 || along > 0 && along < to.length() && at.subtract(to.normalize().scale(along)).length() < 0.8) {
                return false;
            }
        }
        return super.shouldRender(person, seen, x, y, z, partial);
    }

    /** The drowned carry a little of the light they shine with, or nobody would see what they are about to do. */
    @Override
    protected int getBlockLightLevel(HumanoidNpc person, BlockPos at) {
        int light = super.getBlockLightLevel(person, at);
        return GLOWING.contains(role) ? Math.max(light, Overlay.GREAT.contains(role) ? 10 : 7) : light;
    }

    @Override
    protected float getDeathMaxRotation(GeoRenderState state) {
        // The clip falls over by itself.
        return 0;
    }

    /** A blow flushes whoever it hits for a moment; the fallen keep their own colours. */
    @Override
    public int getPackedOverlay(HumanoidNpc person, Void nothing, float u, float partial) {
        return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(person.hurtTime > 0 && person.isAlive()));
    }

    @Override
    public void extractRenderState(HumanoidNpc person, LivingEntityRenderState state, float partial) {
        Onlooker o = Onlookers.of(person);
        ItemStackRenderState main = new ItemStackRenderState();
        ItemStackRenderState off = new ItemStackRenderState();
        itemModelResolver.updateForLiving(main, person.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, person);
        // A hand that shapes a spell or does some work has put the shield aside.
        itemModelResolver.updateForLiving(off, o.isLeftHandBusy() ? ItemStack.EMPTY : person.getOffhandItem(), ItemDisplayContext.THIRD_PERSON_LEFT_HAND, person);
        boolean bow = person.role().weapon().type() == WeaponClass.BOW;
        float yaw = Mth.wrapDegrees(Mth.rotLerp(partial, person.yHeadRotO, person.yHeadRot) - Mth.rotLerp(partial, person.yBodyRotO, person.yBodyRot));
        state.addGeckolibData(FIGURE, new Figure(role + "_" + person.look(), (float) person.role().size(), o.pose(partial),
                person.isDeadOrDying() ? 0 : Math.clamp(yaw, -75, 75), person.isDeadOrDying() ? 0 : person.getXRot(partial),
                Math.clamp((person.deathTime + partial - person.lies() + SINKS) / SINKS, 0, 1), main,
                bow ? Bone.HAND_L : Bone.HAND_R, off));
        super.extractRenderState(person, state, partial);
    }

    @Override
    public void scaleModelForRender(RenderPassInfo<LivingEntityRenderState> pass, float width, float height) {
        float s = 0.9375F * pass.getGeckolibData(FIGURE).size;
        super.scaleModelForRender(pass, width * s, height * s);
        // The last of a body goes into the ground, under its own dust.
        pass.poseStack().translate(0, -0.4F * pass.getGeckolibData(FIGURE).sunk, 0);
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<LivingEntityRenderState> pass, BoneSnapshots bones) {
        Figure f = pass.getGeckolibData(FIGURE);
        for (Bone b : BONES) {
            Quaternionf turn = f.pose.turn(b);
            if (b == Bone.HEAD) {
                turn = headTurn(f, turn);
            }
            turn(bones, b.key(), turn, f.pose.shift(b));
        }
        for (Object[] ring : RINGS) {
            turn(bones, (String) ring[0], new Quaternionf().slerp(f.pose.turn((Bone) ring[1]), 0.5F), f.pose.shift((Bone) ring[1]));
        }
    }

    /** Undoes whatever the trunk does, so that the eyes look where the person looks. */
    private static Quaternionf headTurn(Figure f, Quaternionf own) {
        if (f.yaw == 0 && f.pitch == 0) {
            return own;
        }
        Quaternionf trunk = f.pose.transform(Bone.NECK, new org.joml.Matrix4f()).getNormalizedRotation(new Quaternionf());
        Quaternionf look = new Quaternionf().rotationYXZ(-f.yaw * Mth.DEG_TO_RAD, f.pitch * Mth.DEG_TO_RAD, 0);
        return trunk.conjugate().mul(look).mul(own);
    }

    /** GeckoLib's axes are those of a body seen from behind: X and Z point the other way. */
    private static void turn(BoneSnapshots bones, String name, Quaternionf q, Vector3f shift) {
        bones.ifPresent(name, s -> {
            Vector3f a = new Quaternionf(-q.x, q.y, -q.z, q.w).getEulerAnglesZYX(new Vector3f());
            s.setRotation(a.x, a.y, a.z).setTranslation(shift.x, shift.y, -shift.z);
        });
    }

    @Override
    public void preRenderPass(RenderPassInfo<LivingEntityRenderState> pass, SubmitNodeCollector out) {
        super.preRenderPass(pass, out);
        Figure f = pass.getGeckolibData(FIGURE);
        hold(pass, f.main, f.mainHand);
        hold(pass, f.off, Bone.HAND_L);
    }

    private static void hold(RenderPassInfo<LivingEntityRenderState> pass, ItemStackRenderState item, Bone hand) {
        if (item.isEmpty()) {
            return;
        }
        pass.model().getBone(hand.key()).ifPresent(bone -> pass.addPerBoneRender(bone, (p, b, collector) -> {
            var stack = p.poseStack();
            stack.pushPose();
            // From GeckoLib's axes to the body's, then into the fist.
            stack.rotateDegrees(com.mojang.math.Axis.YP, 180);
            stack.mulPose(Bones.grip());
            item.submit(stack, collector, p.packedLight(), OverlayTexture.NO_OVERLAY, 0);
            stack.popPose();
        }));
    }
}
