package dev.dynasty.mod.combat;

import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Gear;
import dev.dynasty.mod.DynastyMod;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.Equippable;

/**
 * A suit of armour or a helmet. What it stops is in {@code data/dynasty/combat/armours.json}, what it weighs in {@code gear.json},
 * and how it looks on somebody is a matter for the client's wardrobe.
 */
public final class ArmourItem extends Item {
    /** Minecraft's armour points of a suit, by kind. They only count against Minecraft's own creatures. */
    private static final int[] POINTS = {3, 4, 8, 12};

    private final String kind;
    private final boolean helmet;

    ArmourItem(Properties properties, String kind, boolean helmet) {
        super(against(properties, kind, helmet));
        this.kind = kind;
        this.helmet = helmet;
    }

    private static Properties against(Properties p, String kind, boolean helmet) {
        int n = Gear.KINDS.indexOf(kind);
        EquipmentSlot slot = helmet ? EquipmentSlot.HEAD : EquipmentSlot.CHEST;
        AttributeModifier points = new AttributeModifier(DynastyMod.id(helmet ? "helmet" : "suit"), helmet ? POINTS[n] / 3 : POINTS[n], AttributeModifier.Operation.ADD_VALUE);
        return p.component(DataComponents.EQUIPPABLE, Equippable.builder(slot).setEquipSound(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(n < 2 ? DynastySounds.SADDLE : DynastySounds.SHEATHE)).setDamageOnHurt(false).build())
                .component(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true))
                .attributes(ItemAttributeModifiers.builder().add(Attributes.ARMOR, points, EquipmentSlotGroup.bySlot(slot)).build());
    }

    /** @return one of {@link Gear#KINDS} */
    public String kind() {
        return kind;
    }

    /** @return whether it goes on the head */
    public boolean isHelmet() {
        return helmet;
    }

    /**
     * @param stack such a piece
     * @return what it does for whoever wears it
     */
    public Gear.Piece piece(ItemStack stack) {
        return Combat.content().gear(kind, Make.of(stack));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Make.name(stack, super.getName(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        Optional<Gear.Piece> piece = Optional.of(piece(stack));
        Optional<Gear.Piece> suit = helmet ? Optional.empty() : piece;
        Optional<Gear.Piece> head = helmet ? piece : Optional.empty();
        var bare = Combat.content().armour("none");
        var worn = Gear.worn(bare, suit, head);
        lines.accept(Component.translatable(helmet ? "dynasty.armour.helmet" : "dynasty.armour.suit").withStyle(ChatFormatting.GRAY));
        lines.accept(Make.line(stack));
        for (DamageType t : DamageType.values()) {
            long stops = Math.round(worn.resistance(t) * 100);
            if (stops > 0) {
                lines.accept(Component.translatable("dynasty.armour.stops." + t.key(), stops).withStyle(ChatFormatting.DARK_AQUA));
            }
        }
        lines.accept(Component.translatable("dynasty.armour.poise", Math.round(worn.poise() - bare.poise())).withStyle(ChatFormatting.DARK_AQUA));
        long burden = Math.round((Gear.effort(suit, head) - 1) * 100);
        if (burden > 0) {
            lines.accept(Component.translatable("dynasty.armour.burden", burden).withStyle(ChatFormatting.DARK_GRAY));
        }
        Enchanted.lines(stack, lines);
    }
}
