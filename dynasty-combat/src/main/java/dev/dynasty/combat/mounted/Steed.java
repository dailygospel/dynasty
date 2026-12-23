package dev.dynasty.combat.mounted;

import dev.dynasty.combat.Armour;

/**
 * A kind of horse.
 *
 * @param id name in the data
 * @param health points of health
 * @param speed blocks per tick at a full gallop
 * @param acceleration blocks per tick gained every tick
 * @param weight how much force stands behind it; 1 is a riding horse
 * @param armour what it wears
 */
public record Steed(String id, double health, double speed, double acceleration, double weight, Armour armour) {
}
