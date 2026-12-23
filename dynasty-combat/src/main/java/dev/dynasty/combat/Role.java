package dev.dynasty.combat;

import dev.dynasty.combat.brain.Temper;
import java.util.List;
import java.util.Optional;

/**
 * A kind of fighter that nobody plays.
 *
 * @param id name in the data
 * @param weapon weapon
 * @param shield shield id, if it carries one
 * @param armour armour
 * @param health points of health
 * @param speed walking speed as Minecraft's attribute
 * @param size size relative to a grown human
 * @param side whom it fights for
 * @param looks how many different people it comes in; odd ones are women, if the role has any
 * @param spells what it can cast, by name
 * @param temper how it fights
 */
public record Role(String id, Weapon weapon, Optional<String> shield, Armour armour, double health, double speed, double size, Side side, int looks,
                   List<String> spells, Temper temper) {
    /** Who stands together. */
    public enum Side {
        /** Everybody who keeps the king's peace. */
        CROWN,
        /** Those who live by breaking it. */
        OUTLAW,
        /** The dead under the hill. */
        DROWNED
    }

    /** Defensive copy. */
    public Role {
        spells = List.copyOf(spells);
    }
}
