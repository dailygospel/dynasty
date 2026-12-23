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
 */
public record War(KingdomPair pair, KingdomId attacker, long begun, int won, int lost, long next, long truce) {
    /** @return whether they are fighting, and not merely keeping apart */
    public boolean open() {
        return truce < 0;
    }

    /** @return who was attacked */
    public KingdomId defender() {
        return pair.a().equals(attacker) ? pair.b() : pair.a();
    }

    /**
     * @param k a kingdom
     * @return whether it takes part
     */
    public boolean involves(KingdomId k) {
        return pair.a().equals(k) || pair.b().equals(k);
    }

    War scored(boolean byAttacker, long nextDay) {
        return new War(pair, attacker, begun, won + (byAttacker ? 1 : 0), lost + (byAttacker ? 0 : 1), nextDay, truce);
    }

    War later(long nextDay) {
        return new War(pair, attacker, begun, won, lost, nextDay, truce);
    }

    War ended(long until) {
        return new War(pair, attacker, begun, won, lost, next, until);
    }
}
