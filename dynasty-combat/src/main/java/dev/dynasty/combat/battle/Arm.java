package dev.dynasty.combat.battle;

import dev.dynasty.combat.Role;
import dev.dynasty.combat.WeaponClass;

/** How somebody fights in a battle, which decides whom they stand with. */
public enum Arm {
    /** Shields, swords and axes. */
    FOOT,
    /** Archers on foot. */
    BOW,
    /** Everybody in a saddle. */
    HORSE;

    /**
     * @param role kind of fighter
     * @return where they belong
     */
    public static Arm of(Role role) {
        return role.steed().isPresent() ? HORSE : role.weapon().type() == WeaponClass.BOW ? BOW : FOOT;
    }
}
