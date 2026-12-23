package dev.dynasty.strategy.realm;

/** Kinds of recorded event. Each has a sentence template in {@code lang/chronicle.*.json}. */
public enum ChronicleKind {
    /** {0} kingdom, {1} ruler, {2} clan. */
    KINGDOM_FOUNDED(3),
    /** {0} new kingdom, {1} clan, {2} old kingdom. */
    KINGDOM_SECEDED(3),
    /** {0} kingdom, {1} conqueror. */
    KINGDOM_DESTROYED(2),
    /** {0} attacker, {1} defender. */
    WAR_DECLARED(2),
    /** {0} and {1} kingdoms, {2} years. */
    PEACE_MADE(3),
    /** {0} settlement, {1} old kingdom, {2} new kingdom. */
    HOLDING_TAKEN(3),
    /** {0} settlement. */
    SETTLEMENT_RUINED(1),
    /** {0} ruler, {1} kingdom. */
    RULER_SUCCEEDED(2),
    /** {0} ruler, {1} kingdom, {2} age. */
    RULER_DIED(3),
    /** {0} clan, {1} kingdom. */
    THRONE_PASSED(2),
    /** {0} clan, {1} kingdom. */
    CLAN_EXTINCT(2),
    /** {0} clan, {1} kingdom. */
    CLAN_RAISED(2),
    /** {0} lord, {1} kingdom, {2} lord, {3} kingdom. */
    ROYAL_MARRIAGE(4),
    /** {0} region. */
    PLAGUE(1),
    /** {0} settlement. */
    FAMINE(1),
    /** {0} child, {1} kingdom. */
    HEIR_BORN(2),
    /** {0} lord, {1} clan, {2} kingdom. */
    FEALTY_SWORN(3),
    /** {0} clan, {1} kingdom. */
    FEALTY_BROKEN(2),
    /** {0} settlement, {1} clan. */
    FIEF_GRANTED(2),
    /** {0} kingdom, {1} marshal, {2} enemy. */
    HOST_RAISED(3),
    /** {0} winner, {1} its marshal, {2} loser, {3} nearest settlement, {4} number of the dead. */
    BATTLE_WON(5),
    /** {0} kingdom, {1} settlement. */
    LAND_PLUNDERED(2),
    /** {0} and {1} kingdoms. */
    TRUCE_MADE(2);

    private final int arguments;

    ChronicleKind(int arguments) {
        this.arguments = arguments;
    }

    /** @return number of template arguments */
    public int arguments() {
        return arguments;
    }

    /** @return key of the sentence template */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
