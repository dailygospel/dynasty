package dev.dynasty.rpg.magic;

import dev.dynasty.combat.DamageType;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import java.util.Optional;

/**
 * A spell: a gesture, a shape and an effect.
 *
 * @param id name in the data
 * @param title display name
 * @param text what it does, as shown to the player
 * @param school discipline
 * @param mana what it costs
 * @param gesture name of the casting animation
 * @param pace share of the usual walking speed while casting
 * @param bolt the missile it throws; empty for spells that work on the caster
 * @param heal points of health it restores to the caster
 * @param colour signature colour, 0xRRGGBB
 */
public record Spell(String id, String title, String text, Skill school, double mana, String gesture, double pace, Optional<Bolt> bolt,
                    double heal, int colour) {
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

    /** Checks that it does something. */
    public Spell {
        if (bolt.isEmpty() && heal <= 0 || mana <= 0) {
            throw new IllegalArgumentException(id + " does nothing, or for nothing");
        }
    }

    /**
     * @param sheet caster
     * @return how much stronger than written it is in these hands
     */
    public double power(Sheet sheet) {
        return 1 + 0.05 * (sheet.get(school.governor()) - 3) + 0.006 * (sheet.get(school) - Sheet.UNTRAINED);
    }
}
