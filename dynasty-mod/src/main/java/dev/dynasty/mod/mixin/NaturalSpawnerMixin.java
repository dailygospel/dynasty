package dev.dynasty.mod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Counts the creatures that were there when the counting began. The game asks for the biome each stands in, which may wait
 * for a chunk; what is done in the meantime, such as a player leaving, took creatures out of the map it was going through.
 */
@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
    @ModifyExpressionValue(method = "createState", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getAllEntities()Ljava/lang/Iterable;"))
    private static Iterable<Entity> dynasty$settled(Iterable<Entity> living) {
        List<Entity> all = new ArrayList<>();
        living.forEach(all::add);
        return all;
    }
}
