package dev.dynasty.rpg.work;

import dev.dynasty.rpg.RpgContent;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Magic that is worked into a Masterwork piece for good. It gives whoever carries the piece what a perk would.
 *
 * @param id name in the data
 * @param place what it can be laid on
 * @param title display name
 * @param text what it does; {@code {amount}} stands for how much
 * @param needs value of Enchanting without which nobody can lay it
 * @param crystals ley crystals it takes
 * @param price share of the piece's worth that the work costs
 * @param boons what it gives at its plainest, the one it is about first
 * @param colour its light, 0xRRGGBB
 */
public record Enchantment(String id, Place place, String title, String text, int needs, int crystals, double price, Map<Boon, Double> boons, int colour) {
    /** What can be enchanted. */
    public enum Place {
        /** Whatever one strikes or shoots with. */
        WEAPON,
        /** A shield. */
        SHIELD,
        /** Armour for the body. */
        SUIT,
        /** A helmet. */
        HELMET;

        /** @return name in data and text keys */
        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Points of skill beyond what it needs that double an enchantment. */
    private static final double DOUBLE = 200;

    /** Checks ranges and keeps the order. */
    public Enchantment {
        boons = Collections.unmodifiableMap(new LinkedHashMap<>(boons));
        if (boons.isEmpty() || needs < 0 || needs > Skill.MOST || crystals < 1 || !(price > 0)) {
            throw new IllegalArgumentException("enchantment '" + id + "' makes no sense");
        }
    }

    /**
     * @param sheet who lays it
     * @return whether they know enough
     */
    public boolean isWithin(Sheet sheet) {
        return sheet.get(Skill.ENCHANTING) >= needs;
    }

    /**
     * @param sheet who lays it
     * @param rules content
     * @return how many times as strong as at its plainest it becomes
     */
    public double power(Sheet sheet, RpgContent rules) {
        return (1 + Math.max(0, sheet.get(Skill.ENCHANTING) - needs) / DOUBLE) * (1 + sheet.boon(rules, Boon.POTENCY));
    }

    /**
     * @param power how strong it is
     * @return the amount to be written into its text: percent for shares, points for the rest
     */
    public String amount(double power) {
        double most = boons.values().iterator().next();
        return most < 1 ? Math.round(100 * most * power) + "%" : Long.toString(Math.round(most * power));
    }
}
