package dev.dynasty.mod.combat;

import dev.dynasty.combat.Guard;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A shield for the off hand. Its numbers are in {@code data/dynasty/combat/shields.json}. */
public final class ShieldItem extends Item {
    private final Guard guard;

    ShieldItem(Properties properties, Guard guard) {
        super(properties);
        this.guard = guard;
    }

    /** @return how it blocks */
    public Guard guard() {
        return guard;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("dynasty.shield").withStyle(ChatFormatting.GRAY));
        lines.accept(Component.translatable("dynasty.shield.stability", Math.round(guard.stability() * 100)).withStyle(ChatFormatting.DARK_AQUA));
    }
}
