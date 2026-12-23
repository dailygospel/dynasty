package dev.dynasty.mod.client.screen;

import dev.dynasty.combat.Swing;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.terrain.people.Stop.Rest;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Turns the camera, not the player, to whoever is speaking, so that their face stands above the words. */
public final class Gaze {
    private static float lean;
    private static float yaw;
    private static float pitch;

    /** Head and shoulders, in blocks, that have to fit into what the words leave free. */
    private static final double BUST = 1.2;
    private static final double MOST = 3.4;
    private static Vec3 way = Vec3.ZERO;
    private static double back;
    private static double before;

    private Gaze() {
    }

    /** Follows the conversation; called every tick. */
    public static void tick(Minecraft client) {
        Entity who = TalkScreen.partner(client);
        if (who != null && client.player != null) {
            Vec3 d = eyes(who).subtract(client.player.getEyePosition().add(0, -Vow.sunk(1), 0));
            float toYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float toPitch = Math.clamp((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))) + below(client), -50, 60);
            yaw = lean <= 0 ? toYaw : yaw + Mth.wrapDegrees(toYaw - yaw) * 0.3F;
            pitch = lean <= 0 ? toPitch : pitch + (toPitch - pitch) * 0.3F;
            before = back;
            back = lean <= 0 ? 0 : back + (room(client, who, d) - back) * 0.25;
            way = d.normalize();
        }
        lean = Math.clamp(lean + (who != null ? 0.09F : -0.14F), 0, 1);
    }

    /** How far to step back, so that a face is not all there is to see of somebody who stands close, or sits on a horse. */
    private static double room(Minecraft client, Entity who, Vec3 d) {
        double free = 2 * (TalkScreen.clearing(client) - TalkScreen.bar(client));
        double fits = BUST / (2 * free * Math.tan(Math.toRadians(client.options.fov().get()) / 2)) * (who instanceof HumanoidNpc n ? n.role().size() : 1);
        double want = Math.clamp(Math.max(fits, who.isPassenger() ? 4.4 : 0) - d.length(), 0, MOST);
        if (want <= 0) {
            return 0;
        }
        Vec3 from = client.player.getEyePosition();
        Vec3 dir = d.normalize();
        Vec3 to = from.subtract(dir.scale(want + 0.3));
        double far = client.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player)).getLocation().distanceTo(from);
        // Whoever stands behind the player stays there.
        for (Entity e : client.level.getEntities(client.player, new AABB(from, to).inflate(1), e -> e != who && e != who.getVehicle())) {
            far = Math.min(far, e.getBoundingBox().inflate(0.25).clip(from, to).map(p -> p.distanceTo(from)).orElse(Double.MAX_VALUE));
        }
        return Math.max(0, Math.min(want, far - 0.3));
    }

    /**
     * @param partial how much of the tick has passed
     * @return where the camera stands, seen from the player's eyes
     */
    public static Vec3 step(float partial) {
        return way.scale(-Mth.lerp(partial, before, back) * share());
    }

    /** Where somebody's eyes are; lower than Minecraft believes if they sit. */
    private static Vec3 eyes(Entity who) {
        if (who instanceof HumanoidNpc npc && npc.rest() != Rest.STAND) {
            Onlooker o = Onlookers.of(who);
            if (o != null) {
                float sunk = o.pose(1).transform(Bone.HEAD, new Matrix4f()).getTranslation(new Vector3f()).y - Bone.HEAD.pivot().y();
                return who.getEyePosition().add(0, sunk * Swing.SCALE / 16 * npc.role().size(), 0);
            }
        }
        return who.getEyePosition();
    }

    /** How far below the face the camera has to look, in degrees, for it to stand in the middle of what the words leave free. */
    private static float below(Minecraft client) {
        double up = 1 - 2 * TalkScreen.clearing(client);
        return (float) Math.toDegrees(Math.atan(up * Math.tan(Math.toRadians(client.options.fov().get()) / 2)));
    }

    /** @return share of the camera's direction that belongs to the conversation, 0 to 1 */
    public static float share() {
        float k = Math.clamp(lean, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** @return where the speaker is */
    public static float yaw() {
        return yaw;
    }

    /** @return how far down to look */
    public static float pitch() {
        return pitch;
    }
}
