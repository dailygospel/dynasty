package dev.dynasty.combat;

import java.util.Optional;

/**
 * A weapon as the rules see it.
 *
 * @param id name in the data, and of the item
 * @param type family
 * @param damage harm of an ordinary blow, or of an arrow from a full draw
 * @param haft blocks from the hand to where the striking part begins
 * @param reach blocks from the hand to the tip
 * @param girth blocks around the blade that still count as a hit
 * @param guard how it blocks; empty if it cannot
 * @param moves how it is swung
 * @param couched whether a rider lowers it and lets the horse do the work
 */
public record Weapon(String id, WeaponClass type, Damage damage, double haft, double reach, double girth, Optional<Guard> guard,
                     Moveset moves, boolean couched) {
    /** Checks ranges. */
    public Weapon {
        if (!(haft >= 0 && reach > haft && reach < 4 && girth > 0 && girth < 0.5)) {
            throw new IllegalArgumentException(id + ": blade from " + haft + " to " + reach + ", girth " + girth);
        }
    }

    /** @return whether it is all edge from the hand on, so that it is worn in a sheath */
    public boolean isBlade() {
        return type != WeaponClass.UNARMED && type != WeaponClass.BOW && haft < 0.3;
    }
}
