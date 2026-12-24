package dev.dynasty.strategy.war;

import dev.dynasty.strategy.id.SettlementId;

/**
 * Two hosts drawn up across from each other.
 *
 * @param id id
 * @param attacker host that marched
 * @param defender host that came to stop it
 * @param x middle of the field, blocks
 * @param z middle of the field, blocks
 * @param faceX way from the attacker's side to the defender's
 * @param faceZ way from the attacker's side to the defender's
 * @param near settlement that gives it its name
 * @param at strategic tick at which it begins
 * @param assault whether the attacker storms the walls of {@code near}, and the defender is its garrison
 */
public record Battle(int id, int attacker, int defender, int x, int z, double faceX, double faceZ, SettlementId near, long at, boolean assault) {
    /**
     * @param host one of the two
     * @return whether that is the attacker
     */
    public boolean attacks(int host) {
        return host == attacker;
    }

    /**
     * @param later strategic tick
     * @return the same battle, put off
     */
    Battle at(long later) {
        return new Battle(id, attacker, defender, x, z, faceX, faceZ, near, later, assault);
    }
}
