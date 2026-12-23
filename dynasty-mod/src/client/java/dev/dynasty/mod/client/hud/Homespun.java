package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.combat.WeaponItem;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** Minecraft's own swords and axes are tools here, and say so before somebody takes one into a fight. */
final class Homespun {
    private Homespun() {
    }

    static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (Known.sheet().isPresent() && is(stack)) {
                lines.add(Math.min(1, lines.size()), Component.translatable("dynasty.item.homespun").withStyle(ChatFormatting.GOLD));
            }
        });
    }

    /**
     * @param stack an item
     * @return whether it looks like a weapon and is none
     */
    static boolean is(ItemStack stack) {
        var modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        return !(stack.getItem() instanceof WeaponItem) && modifiers != null
                && modifiers.modifiers().stream().anyMatch(m -> m.attribute().is(Attributes.ATTACK_DAMAGE));
    }
}
