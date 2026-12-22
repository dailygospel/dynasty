package dev.dynasty.combat;

/**
 * A strike as it reaches somebody.
 *
 * @param damage harm before armour
 * @param poiseDamage how much it batters
 * @param guardDamage how hard it is to block
 * @param heavy whether a weapon alone cannot stop it cleanly
 * @param missile whether it flew here
 * @param angle degrees between where the victim faces and where the strike comes from, 0 to 180
 */
public record Blow(Damage damage, double poiseDamage, double guardDamage, boolean heavy, boolean missile, double angle) {
}
