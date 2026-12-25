package dev.dynasty.strategy.war;

import java.util.Locale;

/** What a war is said to be about. */
public enum Cause {
    /** They never got on. */
    GRUDGE,
    /** Whoever began it wanted more. */
    AMBITION,
    /** Land of the attacker's people is in the defender's hands. */
    CLAIM,
    /** The defender has grown too great. */
    OVERGROWN,
    /** An ally was attacked. */
    ALLIANCE,
    /** The defender was a vassal of the attacker until yesterday. */
    REBELLION;

    /** @return name in language files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
