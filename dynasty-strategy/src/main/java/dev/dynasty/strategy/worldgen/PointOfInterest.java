package dev.dynasty.strategy.worldgen;

import dev.dynasty.strategy.id.RegionId;

/**
 * A place worth finding that is not a settlement.
 *
 * @param kind kind
 * @param name display name
 * @param x block x
 * @param z block z
 * @param region region it lies in
 */
public record PointOfInterest(Kind kind, String name, int x, int z, RegionId region) {
    /** Kinds of place. */
    public enum Kind {
        /** A settlement destroyed during recorded history. */
        RUIN,
        /** Sealed vault of the fallen Imperium. */
        IMPERIAL_VAULT,
        /** Ancient burial mound. */
        BARROW,
        /** Outlaw camp. */
        BANDIT_HIDEOUT,
        /** Mine lost to the blight. */
        BLIGHTED_MINE,
        /** Where ley energy surfaces. */
        LEY_WELL,
        /** Den of something large. */
        MONSTER_LAIR,
        /** Refuge of a recluse. */
        HERMIT_SHRINE
    }
}
