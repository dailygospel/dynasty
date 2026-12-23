package dev.dynasty.content;

/** What kind of soldier somebody is. Every culture has its own name, clothes and arms for each. */
public enum TroopKind {
    /** A farmer with a blade and a borrowed shield. */
    LEVY(1),
    /** Trained to stand in a line. */
    FOOTMAN(2),
    /** The best of those who fight on foot. */
    GUARDSMAN(3),
    /** Trained with the bow. */
    BOWMAN(2),
    /** The best of the archers. */
    MARKSMAN(3),
    /** Fights from a light horse. */
    RIDER(2),
    /** Heavy horse, with a lance. */
    LANCER(3);

    private final int tier;

    TroopKind(int tier) {
        this.tier = tier;
    }

    /** @return how much of a soldier they are, 1 to 3 */
    public int tier() {
        return tier;
    }

    /** @return whether they ride */
    public boolean rides() {
        return this == RIDER || this == LANCER;
    }

    /** @return whether they are archers on foot */
    public boolean shoots() {
        return this == BOWMAN || this == MARKSMAN;
    }

    /** @return the key used in content files */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
