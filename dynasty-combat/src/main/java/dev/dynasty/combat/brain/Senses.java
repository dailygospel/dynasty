package dev.dynasty.combat.brain;

import dev.dynasty.combat.Fighter;

/**
 * What a fighter knows about its enemy in one tick.
 *
 * @param distance blocks between the two, on the ground
 * @param foe the enemy, if it fights by the same rules; else null
 * @param foeFacing degrees between where the enemy looks and where this fighter stands
 * @param clear whether nothing stands between them
 * @param turn whether it is this fighter's turn to attack, when several share an enemy
 */
public record Senses(double distance, Fighter foe, double foeFacing, boolean clear, boolean turn) {
}
