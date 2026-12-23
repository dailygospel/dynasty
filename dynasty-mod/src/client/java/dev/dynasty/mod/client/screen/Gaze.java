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
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Turns the camera, not the player, to whoever is speaking, so that their face stands above the words. */
public final class Gaze {
    private static float lean;
    private static float yaw;
    private static float pitch;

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
        }
        lean = Math.clamp(lean + (who != null ? 0.09F : -0.14F), 0, 1);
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
