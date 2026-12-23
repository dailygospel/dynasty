package dev.dynasty.rpg.standing;

/** What a player has become in the eyes of the world. */
public enum Rank {
    /** Nobody in particular. */
    WANDERER(0, 4),
    /** Somebody whose sword is worth paying for. */
    SELLSWORD(50, 8),
    /** Head of a house that has sworn fealty. */
    VASSAL(200, 12);

    private final int renown;
    private final int soldiers;

    Rank(int renown, int soldiers) {
        this.renown = renown;
        this.soldiers = soldiers;
    }

    /** @return renown at which the world grants it; a vassal may also be made earlier, by an oath somebody speaks for */
    public int renown() {
        return renown;
    }

    /** @return hired soldiers that will follow somebody of this rank */
    public int soldiers() {
        return soldiers;
    }

    /**
     * @param renown fame
     * @param sworn whether they have sworn fealty
     * @return the rank that makes
     */
    public static Rank of(int renown, boolean sworn) {
        return sworn ? VASSAL : renown >= SELLSWORD.renown ? SELLSWORD : WANDERER;
    }

    /** @return name in the language file */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
