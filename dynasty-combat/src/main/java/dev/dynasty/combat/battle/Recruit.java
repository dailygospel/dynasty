package dev.dynasty.combat.battle;

/**
 * Somebody who can be sent into a battle.
 *
 * @param role kind of fighter, by name
 * @param tier how much of a soldier they are, 1 to 3
 */
public record Recruit(String role, int tier) {
}
