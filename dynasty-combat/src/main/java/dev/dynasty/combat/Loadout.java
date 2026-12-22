package dev.dynasty.combat;

import java.util.Optional;

/**
 * What a fighter holds and wears.
 *
 * @param weapon weapon in the main hand
 * @param shield shield in the other hand; empty if there is none, or no hand free for it
 * @param armour armour
 */
public record Loadout(Weapon weapon, Optional<Guard> shield, Armour armour) {
    /** Two hands on a weapon leave none for a shield. */
    public Loadout {
        if (weapon.type() != WeaponClass.ONE_HANDED && weapon.type() != WeaponClass.UNARMED) {
            shield = Optional.empty();
        }
    }

    /** @return the better of shield and weapon; empty if neither can block */
    public Optional<Guard> guard() {
        return shield.or(weapon::guard);
    }
}
