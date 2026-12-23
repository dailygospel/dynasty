package dev.dynasty.mod.mixin;

import dev.dynasty.mod.combat.DynastySounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Players cry out in the voice of the character they made, and may eat although nobody is ever hungry. */
@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void dynasty$hurt(DamageSource source, CallbackInfoReturnable<SoundEvent> result) {
        result.setReturnValue(DynastySounds.Voice.HURT.of((Player) (Object) this));
    }

    @Inject(method = "canEat", at = @At("HEAD"), cancellable = true)
    private void dynasty$eat(boolean always, CallbackInfoReturnable<Boolean> result) {
        result.setReturnValue(true);
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void dynasty$death(CallbackInfoReturnable<SoundEvent> result) {
        result.setReturnValue(DynastySounds.Voice.DEATH.of((Player) (Object) this));
    }
}
