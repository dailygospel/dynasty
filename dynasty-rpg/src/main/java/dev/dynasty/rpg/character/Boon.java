package dev.dynasty.rpg.character;

/** What a perk can change. The amounts are shares, so 0.3 means thirty percent, unless said otherwise. */
public enum Boon {
    /** More harm with the blow after a perfect block. */
    RIPOSTE,
    /** Less stamina for strikes that follow another. */
    FLOW,
    /** More strain on guards. */
    SUNDER,
    /** More harm with heavy blows. */
    HEADLONG,
    /** Less stamina lost when a blow is blocked. */
    BULWARK,
    /** Stamina points regained by a perfect block, on top of the usual. */
    REBOUND,
    /** Arrows stray less. */
    STEADY,
    /** The bow is drawn faster. */
    SWIFT_DRAW,
    /** Fire burns longer. */
    KINDLING,
    /** More harm by frost to those already chilled. */
    SHATTER,
    /** Stamina points restored by healing. */
    SECOND_WIND,
    /** Companions nearby are healed by this share. */
    COMMUNION
}
