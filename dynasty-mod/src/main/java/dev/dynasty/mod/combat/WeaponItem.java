package dev.dynasty.mod.combat;

import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.DamageType;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** Something to fight with by DYNASTY's rules. Its numbers are in {@code data/dynasty/combat/weapons.json}. */
public final class WeaponItem extends Item {
    private final Weapon weapon;

    WeaponItem(Properties properties, Weapon weapon) {
        super(properties);
        this.weapon = weapon;
    }

    /** @return the weapon */
    public Weapon weapon() {
        return weapon;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        String type = weapon.type().name().toLowerCase(Locale.ROOT);
        lines.accept(Component.translatable("dynasty.weapon." + type).withStyle(ChatFormatting.GRAY));
        for (Map.Entry<DamageType, Double> e : weapon.damage().amounts().entrySet()) {
            lines.accept(Component.translatable("dynasty.damage." + e.getKey().key(), Math.round(e.getValue())).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (weapon.type() != WeaponClass.BOW) {
            lines.accept(Component.translatable("dynasty.weapon.reach", String.format(Locale.ROOT, "%.1f", weapon.reach() + 0.7))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
