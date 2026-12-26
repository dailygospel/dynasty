package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.combat.Act;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.client.hud.Overlay;
import dev.dynasty.mod.client.mount.Canter;
import dev.dynasty.mod.client.prefs.Pace;
import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.screen.Gaze;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.client.fx.Halos;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.AuraState;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws people. The body is a {@link PersonMesh}, {@code people/<role>_<look>.json}; the pose is the {@link Onlooker}'s, so
 * that everybody moves by the same clips as the player.
 */
public final class PersonRenderer extends EntityRenderer<HumanoidNpc, PersonState> {
    /** Those with a part that shines in the dark, {@code <role>_<look>_glow.png}. */
    private static final Set<String> GLOWING = Set.of("drowned_acolyte", "drowned_sentinel", "prelate", "warden", "ash_sentinel", "ash_acolyte", "exarch",
            "barrow_thrall", "barrow_bowman", "barrow_king", "blighted_miner", "blighted_foreman", "ley_shade", "listener", "bone_monk", "abbot", "vesper", "caldren",
            "dace", "decimus", "ysolt", "lantern_adept", "lantern_magus");
    /** Everybody is drawn as large as Minecraft draws a player. */
    private static final float SCALE = 0.9375F;
    private static final float SINKS = 8;
    /** Light on the face of somebody who is speaking, however dark the room. */
    private static final int FOOTLIGHT = 11;
    /** Pixels from the wrist to the middle of the fist, blocks up the pole at which a standard is held, and squared blocks beyond which it is drawn more simply. */
    private static final float GRASP = 1.5F;
    private static final float GRIP = 1.05F;
    private static final double FAR = 30 * 30;
    /** Ticks after a last breath until the eyes close. */
    private static final int LAST_LOOK = 9;

    /**
     * What was last found out about somebody.
     *
     * @param now their clock at that moment
     * @param state how they looked
     */
    private record Look(float now, PersonState state) {
    }

    private final Map<HumanoidNpc, Look> last = new WeakHashMap<>();
    private final String role;
    private final ItemModelResolver items;

    /**
     * @param context renderer context
     * @param role whom it draws
     */
    public PersonRenderer(EntityRendererProvider.Context context, String role) {
        super(context);
        this.role = role;
        items = context.getItemModelResolver();
        shadowRadius = 0.45F;
    }

    @Override
    public PersonState createRenderState() {
        return new PersonState();
    }

    /** Names are shown beside the crosshair, not above heads. */
    @Override
    public boolean shouldShowName(HumanoidNpc person, double distance) {
        return false;
    }

    /** Whoever stands between the eyes and the one who is speaking steps out of the picture, and nobody is seen from inside their head. */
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
        return person.getEyePosition(partial).distanceToSqr(x, y, z) > 0.3 && super.shouldRender(person, seen, x, y, z, partial);
    }

    /** The drowned carry a little of the light they shine with, or nobody would see what they are about to do. */
    @Override
    protected int getBlockLightLevel(HumanoidNpc person, BlockPos at) {
        int light = super.getBlockLightLevel(person, at);
        if (person == TalkScreen.partner(Minecraft.getInstance())) {
            // It comes up as the camera turns to them.
            light = Math.max(light, Math.round(FOOTLIGHT * Gaze.share()));
        }
        return GLOWING.contains(role) ? Math.max(light, Overlay.GREAT.contains(role) ? 10 : 7) : light;
    }

    @Override
    public void extractRenderState(HumanoidNpc person, PersonState state, float partial) {
        super.extractRenderState(person, state, partial);
        Onlooker o = Onlookers.of(person);
        float now = o.clock(partial);
        state.mainHand = person.role().weapon().type() == WeaponClass.BOW ? Bone.HAND_L : Bone.HAND_R;
        state.size = SCALE * (float) person.role().size();
        state.facing = o.facing(partial);
        state.sunk = Math.clamp((person.deathTime + partial - person.lies() + SINKS) / SINKS, 0, 1);
        // A blow makes them flash for a moment; the rest is told by how they give way.
        // Stone skin is pale, and whoever was called back shines a little out of themselves.
        boolean called = Halos.has(person, AuraState.Mark.CALLED);
        float pale = called ? 0.3F : Halos.has(person, AuraState.Mark.STONE) ? 0.24F : 0;
        state.overlay = OverlayTexture.pack(OverlayTexture.u(person.hurtTime > 8 && Pref.FLASH.isOn() ? 0.16F + pale : pale), OverlayTexture.v(false));
        if (called) {
            state.lightCoords = LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(state.lightCoords), 12), LightCoordsUtil.sky(state.lightCoords));
        }
        state.standard = person.bears();
        Look before = last.get(person);
        if (before != null && before.now == now) {
            // With shaders everybody is drawn twice in every picture, once for the sun.
            state.copy(before.state);
            return;
        }
        last.put(person, new Look(now, state));
        state.main = new ItemStackRenderState();
        state.off = new ItemStackRenderState();
        items.updateForLiving(state.main, person.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, person);
        // A hand that shapes a spell or does some work has put the shield aside.
        items.updateForLiving(state.off, o.isLeftHandBusy() ? ItemStack.EMPTY : person.getOffhandItem(), ItemDisplayContext.THIRD_PERSON_LEFT_HAND, person);
        state.pose = o.pose(partial);
        state.string = person.getMainHandItem().getItem() instanceof WeaponItem w && w.weapon().type() == WeaponClass.BOW && !person.isDeadOrDying() ? o.string(partial) : null;
        state.who = person;
        state.seat = Canter.carry(person, partial);
        if (!state.standard.isEmpty()) {
            state.flag = Flag.wave(person, state.facing, partial);
            state.tilt = o.tilt(partial);
        }

        boolean dead = person.isDeadOrDying();
        Matrix4f[] bones = Skeleton.of(state.pose);
        if (!dead) {
            float yaw = Mth.wrapDegrees(Mth.rotLerp(partial, person.yHeadRotO, person.yHeadRot) - state.facing);
            Skeleton.look(bones, state.pose, Math.clamp(yaw, state.seat == null ? -75 : -120, state.seat == null ? 75 : 120), person.getXRot(partial));
        }
        Cloth.of(person).hang(bones, now, new Vec3(state.x, state.y, state.z), state.facing, person.getId());
        boolean shut = dead ? person.deathTime > LAST_LOOK : Likeness.blinks(now, person.getId());
        state.likeness = new Likeness(Dress.name(role, person.look(), person.arms(), person.isSigned()), bones,
                Likeness.parts(shut, o.act() == Act.STAGGER || dead && !shut || TalkScreen.speaks(Minecraft.getInstance(), person, now)), GLOWING.contains(role));
    }

    @Override
    public void submit(PersonState state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        if (!state.isInvisible) {
            stack.pushPose();
            if (state.seat != null) {
                stack.mulPose(state.seat);
            }
            stack.rotateDegrees(Axis.YP, -state.facing);
            stack.scale(state.size, state.size, state.size);
            // The last of a body goes into the ground, under its own dust.
            stack.translate(0, -0.4F * state.sunk, 0);
            state.likeness.submitSeen(stack, out, state.distanceToCameraSq, state.lightCoords, state.overlay);
            hold(state, state.main, state.mainHand, stack, out);
            hold(state, state.off, Bone.HAND_L, stack, out);
            if (state.string != null) {
                Bowstring.submit(state.who, state.string, state.pose, stack, out, state.distanceToCameraSq, state.lightCoords);
            }
            bear(state, stack, out);
            stack.popPose();
        }
        super.submit(state, stack, out, camera);
    }

    /** A standard stands upright in the fist, whatever the rest of the body does. */
    private static void bear(PersonState state, PoseStack stack, SubmitNodeCollector out) {
        if (state.standard.isEmpty() || state.flag == null) {
            return;
        }
        Vector3f fist = state.pose.transform(Bone.HAND_L, new Matrix4f()).transformPosition(new Vector3f(0, -GRASP, 0)).div(16);
        stack.pushPose();
        // Whoever falls lets go of it, and it comes to lie on the ground.
        float down = Math.clamp((state.tilt - 20) / 65, 0, 1);
        stack.translate(fist.x, Mth.lerp(down, fist.y, 0.1F), fist.z);
        stack.rotateDegrees(Axis.XP, state.tilt);
        stack.translate(0, -GRIP * (1 - down), 0);
        Flag.submit(state.flag, state.standard, false, state.distanceToCameraSq > FAR * Pace.sight(), state.lightCoords, stack, out);
        stack.popPose();
    }

    private static void hold(PersonState state, ItemStackRenderState item, Bone hand, PoseStack stack, SubmitNodeCollector out) {
        if (item.isEmpty()) {
            return;
        }
        stack.pushPose();
        stack.mulPose(Bones.inBlocks(state.pose.transform(hand, new Matrix4f())));
        stack.mulPose(Bones.grip());
        Gear.submit(item, stack, out, state.distanceToCameraSq, state.lightCoords, state.outlineColor);
        stack.popPose();
    }
}
