package dev.dynasty.strategy.war;

/**
 * How a battle ended.
 *
 * @param attackerWon who won
 * @param attackerDead the attacker's people who will not come home
 * @param defenderDead the defender's people who will not come home
 */
public record Toll(boolean attackerWon, Roster attackerDead, Roster defenderDead) {
}
