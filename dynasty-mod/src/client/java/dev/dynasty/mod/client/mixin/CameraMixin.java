package dev.dynasty.mod.client.mixin;

import dev.dynasty.mod.client.combat.Feel;
import dev.dynasty.mod.client.screen.Gaze;
import dev.dynasty.mod.client.screen.Vow;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Why a mixin: Fabric API cannot move the camera, and turning the player instead would spoil their aim. */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow
    private float xRot;
    @Shadow
    private float yRot;

    @Shadow
    private Vec3 position;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void dynasty$jolt(float partial, CallbackInfo ci) {
        float pitch = Feel.pitch(partial);
        float yaw = Feel.yaw(partial);
        if (Math.abs(pitch) + Math.abs(yaw) > 0.01F) {
            setRotation(yRot + yaw, xRot + pitch);
            ((Camera) (Object) this).rotation().rotateZ((float) Math.toRadians(-Feel.roll(partial)));
        }
        float share = Gaze.share();
        if (share > 0) {
            setRotation(yRot + Mth.wrapDegrees(Gaze.yaw() - yRot) * share, xRot + (Gaze.pitch() - xRot) * share);
            setPosition(position.add(Gaze.step(partial)));
        }
        double sunk = Vow.sunk(partial);
        if (sunk > 0) {
            setPosition(position.add(0, -sunk, 0));
        }
    }
}
