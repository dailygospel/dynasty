package dev.dynasty.rpg.magic;

import dev.dynasty.combat.DamageType;
import dev.dynasty.rpg.RpgContent;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A spell: a gesture, a shape and an effect.
 *
 * @param id name in the data
 * @param title display name
 * @param text what it does, as shown to the player
 * @param school discipline
 * @param mana what it costs
 * @param needs value of its discipline without which nobody understands the tome
 * @param gesture name of the casting animation
 * @param pace share of the usual walking speed while casting
 * @param shape what it does
 * @param bolt the missile it throws; empty for spells that throw none
 * @param measures its other numbers, by name; which ones there are depends on the shape
 * @param colour signature colour, 0xRRGGBB
 */
public record Spell(String id, String title, String text, Skill school, double mana, int needs, String gesture, double pace, Shape shape,
                    Optional<Bolt> bolt, Map<String, Double> measures, int colour) {
    /** What spells do, and the numbers each kind goes by. */
    public enum Shape {
        /** Throws something. */
        BOLT,
        /** Closes wounds. */
        MEND("heal"),
        /** Strikes somebody at once and leaps on to others; every leap does {@code fade} of the harm of the one before. */
        CHAIN("harm", "reach", "leap", "bodies", "fade", "poise"),
        /** Falls from the sky after a moment. */
        STARFALL("harm", "reach", "radius", "delay", "poise"),
        /** Takes away whatever burns, chills and poisons. */
        CLEANSE("reach", "seconds", "heal"),
        /** Heals friends and throws back enemies, all around. */
        RADIANCE("heal", "harm", "reach", "poise"),
        /** Takes blows in the caster's stead. */
        WARD("points", "seconds"),
        /** Waits on the ground for an enemy. */
        RUNE("harm", "radius", "seconds", "count", "reach", "poise"),
        /** Turns missiles back. */
        MIRROR("seconds"),
        /** Less harm, but heavier legs. */
        STONE("share", "seconds", "slow"),
        /** One great bound. */
        LEAP("force", "lift"),
        /** A wall out of the ground. */
        EARTH("width", "height", "reach", "seconds"),
        /** A sword made of light. */
        BLADE("seconds"),
        /** A wolf at one's side. */
        WOLF("health", "harm", "seconds", "count"),
        /** Somebody who had fallen stands up again. */
        THRALL("health", "seconds", "reach", "count");

        private final Set<String> measures;

        Shape(String... measures) {
            this.measures = Set.of(measures);
        }

        /** @return whether it is worth casting for practice alone: nothing stands in its way, and nobody needs it */
        public boolean isIdle() {
            return this != BOLT && this != CHAIN && this != STARFALL && this != RUNE;
        }
    }

    /**
     * A missile.
     *
     * @param type kind of harm
     * @param harm points of harm on a clean hit
     * @param speed blocks per tick
     * @param drop blocks per tick squared it falls
     * @param range blocks it flies before it fades
     * @param burst blocks around the impact that are hurt too, for half; 0 for none
     * @param poise how much it batters
     * @param guard how hard it is to block
     * @param pierce how many bodies it passes through
     * @param burning seconds it sets alight
     * @param chill seconds it slows
     */
    public record Bolt(DamageType type, double harm, double speed, double drop, double range, double burst, double poise,
                       double guard, int pierce, double burning, double chill) {
    }

    /** Checks that it has every number it goes by, and no other. */
    public Spell {
        measures = Map.copyOf(measures);
        if (!measures.keySet().equals(shape.measures) || bolt.isPresent() != (shape == Shape.BOLT) || mana <= 0) {
            throw new IllegalArgumentException(id + " goes by " + measures.keySet() + ", but a " + shape + " needs " + shape.measures);
        }
    }

    /**
     * @param name one of the numbers its shape goes by
     * @return the number as written
     */
    public double measure(String name) {
        Double d = measures.get(name);
        if (d == null) {
            throw new IllegalArgumentException(id + " knows no " + name);
        }
        return d;
    }

    /**
     * @param sheet caster
     * @param rules content
     * @return how much stronger than written it is in these hands
     */
    public double power(Sheet sheet, RpgContent rules) {
        return (1 + 0.05 * (sheet.get(school.governor()) - 3) + 0.006 * (sheet.get(school) - Sheet.UNTRAINED)) * (1 + sheet.boon(rules, Boon.MASTERY, school));
    }

    /**
     * @param sheet caster
     * @param rules content
     * @return the mana it costs them
     */
    public double cost(Sheet sheet, RpgContent rules) {
        return mana * (1 - sheet.boon(rules, Boon.THRIFT, school));
    }

    /**
     * @param sheet caster
     * @param rules content
     * @return how many times as long as written it lasts in these hands
     */
    public double lasting(Sheet sheet, RpgContent rules) {
        return 1 + sheet.boon(rules, Boon.LASTING, school);
    }

    /**
     * @param sheet caster
     * @param rules content
     * @return how many times as far as written it reaches in these hands
     */
    public double reaching(Sheet sheet, RpgContent rules) {
        return 1 + sheet.boon(rules, Boon.REACH, school);
    }

    /**
     * @param sheet somebody
     * @return whether they know enough of the discipline to learn it
     */
    public boolean isWithin(Sheet sheet) {
        return sheet.get(school) >= needs;
    }
}
