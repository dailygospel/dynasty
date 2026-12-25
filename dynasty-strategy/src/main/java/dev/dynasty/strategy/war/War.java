package dev.dynasty.strategy.war;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.KingdomPair;

/**
 * A quarrel between two crowns that has come to blows, or the truce that followed.
 *
 * @param pair the two
 * @param attacker which of them began it
 * @param begun day it began
 * @param won battles the attacker won, or marches nobody opposed
 * @param lost battles the attacker lost
 * @param next first day on which hosts may be raised again
 * @param truce day on which the truce ends; negative while there is war
 * @param cause what it is about
 * @param lead who carries the war into the other's land at the moment
 * @param taken holdings the attacker has taken
 * @param ceded holdings the defender has taken
 */
public record War(KingdomPair pair, KingdomId attacker, long begun, int won, int lost, long next, long truce, Cause cause, KingdomId lead, int taken, int ceded) {
    /** @return whether they are fighting, and not merely keeping apart */
    public boolean open() {
        return truce < 0;
    }

    /** @return who was attacked */
    public KingdomId defender() {
        return other(attacker);
    }

    /** @return whose land the war is fought in */
    public KingdomId invaded() {
        return other(lead);
    }

    /**
     * @param k one of the two
     * @return the other
     */
    public KingdomId other(KingdomId k) {
        return pair.a().equals(k) ? pair.b() : pair.a();
    }

    /**
     * @param k a kingdom
     * @return whether it takes part
     */
    public boolean involves(KingdomId k) {
        return pair.a().equals(k) || pair.b().equals(k);
    }

    /**
     * How the war has gone. A holding counts as much as two battles.
     *
     * @param k one of the two
     * @return how far it is ahead; negative if it is behind
     */
    public int score(KingdomId k) {
        int s = won - lost + 2 * (taken - ceded);
        return k.equals(attacker) ? s : -s;
    }

    War scored(KingdomId winner, long nextDay) {
        boolean first = winner.equals(attacker);
        return new War(pair, attacker, begun, won + (first ? 1 : 0), lost + (first ? 0 : 1), nextDay, truce, cause, winner, taken, ceded);
    }

    /** Counts a battle for the walls: whoever is thrown back from them has still come further than the other. */
    War stormed(KingdomId winner, long nextDay) {
        boolean first = winner.equals(attacker);
        return new War(pair, attacker, begun, won + (first ? 1 : 0), lost + (first ? 0 : 1), nextDay, truce, cause, lead, taken, ceded);
    }

    War took(KingdomId winner) {
        boolean first = winner.equals(attacker);
        return new War(pair, attacker, begun, won, lost, next, truce, cause, lead, taken + (first ? 1 : 0), ceded + (first ? 0 : 1));
    }

    War later(long nextDay) {
        return new War(pair, attacker, begun, won, lost, nextDay, truce, cause, lead, taken, ceded);
    }

    War ended(long until) {
        return new War(pair, attacker, begun, won, lost, next, until, cause, lead, taken, ceded);
    }
}
