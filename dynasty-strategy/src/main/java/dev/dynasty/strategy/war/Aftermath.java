package dev.dynasty.strategy.war;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;

/**
 * A battle that has been fought, for those who want to hear about it.
 *
 * @param battle id it had
 * @param day when
 * @param near where
 * @param winner crown that won
 * @param loser crown that lost
 * @param victor marshal of the winners
 * @param beaten marshal of the losers
 * @param winners people the winners brought
 * @param losers people the losers brought
 * @param winnersDead people the winners lost
 * @param losersDead people the losers lost
 * @param assault whether walls were stormed
 */
public record Aftermath(int battle, long day, SettlementId near, KingdomId winner, KingdomId loser, LordId victor, LordId beaten, int winners, int losers,
                        int winnersDead, int losersDead, boolean assault) {
}
