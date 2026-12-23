package dev.dynasty.mod.combat;

import dev.dynasty.combat.Armour;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Gear;
import dev.dynasty.combat.Guard;
import dev.dynasty.combat.Loadout;
import dev.dynasty.combat.Weapon;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** What somebody in the world holds and wears, as the rules see it. Server and client read it alike, so that both expect the same fight. */
public final class Kit {
    private static final Weapon FISTS = Combat.content().weapon("unarmed");
    private static final Armour BARE = Combat.content().armour("none");
    /** Share of a blow that one of Minecraft's armour points stops, and the most they stop together. */
    private static final double POINT = 0.01;
    private static final double MOST = 0.2;

    private Kit() {
    }

    /**
     * @param who anybody
     * @return what they fight with
     */
    public static Loadout loadout(LivingEntity who) {
        ItemStack main = who.getMainHandItem();
        ItemStack off = who.getOffhandItem();
        Weapon weapon = main.getItem() instanceof WeaponItem w ? w.weapon(main) : FISTS;
        Optional<Guard> shield = off.getItem() instanceof ShieldItem s ? Optional.of(s.guard(off)) : Optional.empty();
        return new Loadout(weapon, shield, who instanceof HumanoidNpc npc ? npc.role().armour() : worn(who));
    }

    /**
     * @param who a player
     * @return multiplier for the stamina their blows cost under the weight they wear
     */
    public static double effort(LivingEntity who) {
        return Gear.effort(piece(who, EquipmentSlot.CHEST), piece(who, EquipmentSlot.HEAD));
    }

    /** Minecraft's own armour is better than a shirt, but no match for what DYNASTY's smiths make, and does not add to it. */
    private static Armour worn(LivingEntity who) {
        Optional<Gear.Piece> suit = piece(who, EquipmentSlot.CHEST);
        Optional<Gear.Piece> helmet = piece(who, EquipmentSlot.HEAD);
        if (suit.isPresent() || helmet.isPresent()) {
            return Gear.worn(BARE, suit, helmet);
        }
        int points = who.getArmorValue();
        double stops = Math.min(MOST, points * POINT);
        return points == 0 ? BARE : new Armour("worn", Map.of(DamageType.SLASH, stops, DamageType.PIERCE, stops, DamageType.BLUNT, stops), BARE.poise() + points);
    }

    private static Optional<Gear.Piece> piece(LivingEntity who, EquipmentSlot slot) {
        ItemStack stack = who.getItemBySlot(slot);
        return stack.getItem() instanceof ArmourItem a ? Optional.of(a.piece(stack)) : Optional.empty();
    }
}
