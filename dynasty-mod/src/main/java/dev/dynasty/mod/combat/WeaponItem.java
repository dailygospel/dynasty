package dev.dynasty.mod.combat;

import dev.dynasty.combat.Grade;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.DamageType;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** Something to fight with by DYNASTY's rules. Its numbers are in {@code data/dynasty/combat/weapons.json}. */
public final class WeaponItem extends Item {
    /** One for every grade. */
    private final List<Weapon> makes;

    WeaponItem(Properties properties, Weapon weapon) {
        super(properties);
        this.makes = Arrays.stream(Grade.values()).map(g -> g.make(weapon)).toList();
    }

    /** @return the weapon, plainly made; everything but the harm it does is the same in every grade */
    public Weapon weapon() {
        return makes.getFirst();
    }

    /**
     * @param stack such a weapon
     * @return the weapon as well made as this one is
     */
    public Weapon weapon(ItemStack stack) {
        return makes.get(Make.of(stack).ordinal());
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot) {
        if (BoundBlade.is(stack) && BoundBlade.left(stack, level.getGameTime()) <= 0) {
            stack.setCount(0);
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        return Make.name(stack, super.getName(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        Weapon weapon = weapon(stack);
        String type = weapon.type().name().toLowerCase(Locale.ROOT);
        lines.accept(Component.translatable("dynasty.weapon." + type).withStyle(ChatFormatting.GRAY));
        lines.accept(BoundBlade.is(stack) ? Component.translatable("dynasty.weapon.bound").withColor(0xA78BFF) : Make.line(stack));
        for (Map.Entry<DamageType, Double> e : weapon.damage().amounts().entrySet()) {
            lines.accept(Component.translatable("dynasty.damage." + e.getKey().key(), Math.round(e.getValue())).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (weapon.type() != WeaponClass.BOW) {
            lines.accept(Component.translatable("dynasty.weapon.reach", String.format(Locale.ROOT, "%.1f", weapon.reach() + 0.7))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        Enchanted.lines(stack, lines);
    }
}
