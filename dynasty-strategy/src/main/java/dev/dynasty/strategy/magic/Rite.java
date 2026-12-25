package dev.dynasty.strategy.magic;

import dev.dynasty.strategy.holding.Boons;

/**
 * A ritual that a crown can have its magisters hold, from {@code rituals.json}.
 *
 * @param id name in the data
 * @param title display name
 * @param aether what it burns
 * @param influence what it takes to have the lords bear with it
 * @param gathers days from the first word to the last
 * @param lasts days it works from then on
 * @param curse whether it is laid on the land of an enemy rather than on one's own
 * @param wards whether nobody can plunder land that is under it
 * @param boons what it changes in every holding it touches
 */
public record Rite(String id, String title, int aether, int influence, int gathers, int lasts, boolean curse, boolean wards, Boons boons) {
    /** Checks ranges. */
    public Rite {
        if (aether <= 0 || influence < 0 || gathers < 1 || lasts < 1) {
            throw new IllegalArgumentException("The ritual '" + id + "' costs nothing or does nothing");
        }
    }
}
