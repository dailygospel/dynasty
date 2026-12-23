package dev.dynasty.mod.mixin;

import dev.dynasty.mod.saga.Meals;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Why a mixin: Fabric API tells when somebody begins to eat, but not when any food, Minecraft's own included, has gone down. */
@Mixin(FoodProperties.class)
abstract class FoodPropertiesMixin {
    @Inject(method = "onConsume", at = @At("HEAD"))
    private void dynasty$eaten(Level level, LivingEntity who, ItemStack stack, Consumable how, CallbackInfo info) {
        if (who instanceof ServerPlayer p) {
            Meals.eaten(p, stack);
        }
    }
}
