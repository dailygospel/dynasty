package dev.dynasty.mod.gametest.mixin;

import net.minecraft.gametest.framework.GameTestServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Tests run in the same world every time, unless {@code -Ddynasty.seed} asks for another. */
@Mixin(GameTestServer.class)
abstract class GameTestServerMixin {
    @ModifyArg(method = "<clinit>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldOptions;<init>(JZZ)V"), index = 0)
    private static long dynasty$seed(long seed) {
        return Long.getLong("dynasty.seed", seed);
    }
}
