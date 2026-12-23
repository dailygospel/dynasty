package dev.dynasty.strategy.war;

import dev.dynasty.strategy.id.LordId;

/**
 * What one lord brings to a host.
 *
 * @param lord who leads it
 * @param troops soldiers
 * @param arrived whether it has joined the others
 */
public record Contingent(LordId lord, Roster troops, boolean arrived) {
    Contingent joined() {
        return new Contingent(lord, troops, true);
    }

    Contingent with(Roster next) {
        return new Contingent(lord, next, arrived);
    }
}
