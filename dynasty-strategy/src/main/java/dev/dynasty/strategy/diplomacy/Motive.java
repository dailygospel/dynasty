package dev.dynasty.strategy.diplomacy;

import java.util.Locale;

/** What moves a crown for or against something. Each has a sentence for when it speaks for it and one for when it does not. */
public enum Motive {
    /** How the two get on. */
    FEELING,
    /** Who would win. */
    MIGHT,
    /** What the ruler is like. */
    TEMPER,
    /** Land of one's own people in the other's hands. */
    CLAIM,
    /** The other has grown too great for everybody's comfort. */
    OVERGROWN,
    /** One's own realm is as large as its lords will follow. */
    STRETCHED,
    /** How tired of war everybody is. */
    WEARINESS,
    /** Seals that are already on parchment. */
    TREATY,
    /** Another war that is already being fought. */
    BUSY,
    /** What is in the treasury. */
    COIN,
    /** An enemy both have. */
    COMMON_FOE,
    /** How the war has gone so far. */
    FORTUNE,
    /** A place under siege, one's own or the other's. */
    SIEGE,
    /** How far apart they are. */
    DISTANCE,
    /** Somebody at court has spoken for it. */
    COUNSEL,
    /** The laws one would live under. */
    LAW,
    /** What honour demands of a ruler who has some. */
    HONOUR,
    /** What it asks of everybody: sons, silver, or marching for somebody else's quarrel. */
    BURDEN;

    /** @return name in language files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
