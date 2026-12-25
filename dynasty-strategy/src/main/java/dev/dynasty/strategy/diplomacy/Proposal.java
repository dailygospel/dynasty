package dev.dynasty.strategy.diplomacy;

import java.util.Locale;

/** What one crown can ask of, or do to, another. */
public enum Proposal {
    /** Take up arms. Nobody has to agree to that. */
    WAR(30),
    /** Lay them down again. */
    PEACE(20),
    /** Stand together against everybody else. */
    ALLIANCE(35),
    /** Leave each other alone. */
    PACT(15),
    /** Open the gates to each other's merchants. */
    TRADE(10),
    /** Take the other as one's liege, land and all. Only a crown that is played asks for that. */
    HOMAGE(60);

    private final int influence;

    Proposal(int influence) {
        this.influence = influence;
    }

    /** @return influence it takes to be heard on it at court */
    public int influence() {
        return influence;
    }

    /** @return name in language files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
