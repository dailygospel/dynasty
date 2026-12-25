package dev.dynasty.combat;

import dev.dynasty.combat.brain.Temper;
import dev.dynasty.combat.mounted.Steed;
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
 * @param nature what it is made of
 * @param looks how many different people it comes in; odd ones are women, if the role has any
 * @param spells what it can cast, by name
 * @param steed what it rides; empty for people who walk
 * @param sidearm what it draws when its first weapon is broken or of no more use; empty if it has nothing else
 * @param temper how it fights
 */
public record Role(String id, Weapon weapon, Optional<String> shield, Armour armour, double health, double speed, double size, Side side, Nature nature, int looks,
                   List<String> spells, Optional<Steed> steed, Optional<Weapon> sidearm, Temper temper) {
    /** Who stands together. */
    public enum Side {
        /** Everybody who keeps the king's peace. */
        CROWN,
        /** Those who live by breaking it. */
        OUTLAW,
        /** The dead under the hill, and everything else that lies below and hates whoever breathes. */
        DROWNED
    }

    /** What somebody is made of, and so what comes out where a blade goes in. */
    public enum Nature {
        /** Flesh and blood, with a voice. */
        LIVING,
        /** Flesh and blood, without words. */
        BEAST,
        /** The black water of the drowned vault. */
        WATER,
        /** Cinders around a fire that has not gone out. */
        ASH,
        /** Dry bones and what lies on them. */
        DUST,
        /** What the blight makes of people. */
        BLIGHT,
        /** The light of the ley, in the shape of somebody. */
        STAR
    }

    /** @return whether it still draws breath */
    public boolean breathes() {
        return nature == Nature.LIVING || nature == Nature.BEAST;
    }

    /** Defensive copy. */
    public Role {
        spells = List.copyOf(spells);
    }

    /**
     * @param points other points of health
     * @return the same role, tougher or weaker
     */
    public Role withHealth(double points) {
        return new Role(id, weapon, shield, armour, points, speed, size, side, nature, looks, spells, steed, sidearm, temper);
    }
}
