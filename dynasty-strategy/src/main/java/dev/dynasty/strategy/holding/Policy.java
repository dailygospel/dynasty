package dev.dynasty.strategy.holding;

import java.util.Locale;

/** Standing orders in a holding, besides its taxes. What each does and costs is in {@code holdings.json}. */
public enum Policy {
    /** Everybody who can hold a spear takes a turn on the watch. */
    CONSCRIPTION,
    /** Ale and music on the lord's coin. */
    FESTIVALS,
    /** Curfew, patrols and swift judgement. */
    MARTIAL_LAW,
    /** No tolls: traders come from far away, and pay nothing for it. */
    FREE_MARKET;

    /** @return name in data and language files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
