package dev.dynasty.mod.combat;

import dev.dynasty.combat.Grade;
import dev.dynasty.combat.Guard;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A shield for the off hand. Its numbers are in {@code data/dynasty/combat/shields.json}. */
public final class ShieldItem extends Item {
    /** One for every grade. */
    private final List<Guard> makes;

    ShieldItem(Properties properties, Guard guard) {
        super(properties);
        this.makes = Arrays.stream(Grade.values()).map(g -> g.make(guard)).toList();
    }

    /**
     * @param stack such a shield
     * @return how it blocks
     */
    public Guard guard(ItemStack stack) {
        return makes.get(Make.of(stack).ordinal());
    }

    @Override
    public Component getName(ItemStack stack) {
        return Make.name(stack, super.getName(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("dynasty.shield").withStyle(ChatFormatting.GRAY));
        lines.accept(Make.line(stack));
        lines.accept(Component.translatable("dynasty.shield.stability", Math.round(guard(stack).stability() * 100)).withStyle(ChatFormatting.DARK_AQUA));
        Enchanted.lines(stack, lines);
    }
}
