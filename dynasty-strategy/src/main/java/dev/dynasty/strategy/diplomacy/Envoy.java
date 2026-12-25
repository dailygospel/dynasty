package dev.dynasty.strategy.diplomacy;

import dev.dynasty.strategy.id.KingdomId;

/**
 * Somebody who waits for an answer. Crowns that nobody plays make up their minds on the spot; one that is played takes its time.
 *
 * @param from crown that sent them
 * @param to crown whose answer they wait for
 * @param what what they offer
 * @param until day on which they ride home
 */
public record Envoy(KingdomId from, KingdomId to, Proposal what, long until) {
    /** Days an envoy waits. */
    public static final int PATIENCE = 6;
}
