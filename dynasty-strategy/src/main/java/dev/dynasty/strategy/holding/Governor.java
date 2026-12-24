package dev.dynasty.strategy.holding;

import dev.dynasty.strategy.realm.Skills;

/**
 * Somebody who looks after a holding while its lord is away.
 *
 * @param who a companion's id, or {@code lord:} and the number of a noble
 * @param name display name
 * @param skills what they are good at; 9 is ordinary
 */
public record Governor(String who, String name, Skills skills) {
    private static final int ORDINARY = 9;
    private static final double WEIGHT = 0.7;
    private static final double COIN = 0.015;

    /** @return what they change, for better or worse */
    public Boons boons() {
        return new Boons(java.util.Map.of(
                Boon.PROSPERITY, WEIGHT * (skills.stewardship() - ORDINARY),
                Boon.DUES, COIN * (skills.stewardship() - ORDINARY),
                Boon.SECURITY, WEIGHT * (skills.martial() - ORDINARY),
                Boon.LOYALTY, WEIGHT * (skills.diplomacy() - ORDINARY)));
    }
}
