package dev.dynasty.strategy.war;

import dev.dynasty.strategy.id.SettlementId;

/**
 * What a siege has left of somebody's walls.
 *
 * @param at the place
 * @param gate whether its gate is broken
 * @param breach whether there is a hole in its wall
 * @param left work that is still to be done, 1 for all of it
 */
public record Scars(SettlementId at, boolean gate, boolean breach, double left) {
    Scars mended(double by) {
        return new Scars(at, gate, breach, left - by);
    }

    Scars and(boolean moreGate, boolean moreBreach) {
        return new Scars(at, gate || moreGate, breach || moreBreach, 1);
    }
}
