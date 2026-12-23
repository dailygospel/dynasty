package dev.dynasty.mod.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Turns the camera, not the player, to whoever is speaking, so that their face stands above the words. */
public final class Gaze {
    /** How far below the face the camera looks, in degrees. */
    private static final float BELOW = 15;

    private static float lean;
    private static float yaw;
    private static float pitch;

    private Gaze() {
    }

    /** Follows the conversation; called every tick. */
    public static void tick(Minecraft client) {
        Entity who = TalkScreen.partner(client);
        if (who != null && client.player != null) {
            Vec3 d = who.getEyePosition().subtract(client.player.getEyePosition());
            float toYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float toPitch = Math.clamp((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))) + BELOW, -50, 60);
            yaw = lean <= 0 ? toYaw : yaw + Mth.wrapDegrees(toYaw - yaw) * 0.3F;
            pitch = lean <= 0 ? toPitch : pitch + (toPitch - pitch) * 0.3F;
        }
        lean = Math.clamp(lean + (who != null ? 0.09F : -0.14F), 0, 1);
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
