package dev.dynasty.mod.client.render;

import dev.dynasty.combat.Grade;
import dev.dynasty.mod.combat.ArmourItem;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.Guise;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** What a player's character looks like in the armour they have on at this moment. */
final class Attire {
    private Attire() {
    }

    /**
     * @param who a player
     * @return name of their look, followed by the suit and the helmet they wear, like {@code wanderer_squire_12/mail-fine_plate}; empty
     *         if they look like themselves
     */
    static String of(LivingEntity who) {
        String look = Guise.worn(who);
        if (look.isEmpty()) {
            return look;
        }
        String suit = piece(who.getItemBySlot(EquipmentSlot.CHEST), false);
        String helmet = piece(who.getItemBySlot(EquipmentSlot.HEAD), true);
        return suit.isEmpty() && helmet.isEmpty() ? look : look + "/" + suit + "-" + helmet;
    }

    /** From this grade on it is a richer make, for armour as for weapons. */
    static boolean isRich(ItemStack stack) {
        return Make.of(stack).compareTo(Grade.SUPERB) >= 0;
    }

    private static String piece(ItemStack stack, boolean helmet) {
        return stack.getItem() instanceof ArmourItem a && a.isHelmet() == helmet ? (isRich(stack) ? "fine_" : "") + a.kind() : "";
    }
}
