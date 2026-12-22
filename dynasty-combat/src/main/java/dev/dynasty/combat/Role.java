package dev.dynasty.combat;

import dev.dynasty.combat.brain.Temper;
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
 * @param temper how it fights
 */
public record Role(String id, Weapon weapon, Optional<String> shield, Armour armour, double health, double speed, double size, Temper temper) {
}
