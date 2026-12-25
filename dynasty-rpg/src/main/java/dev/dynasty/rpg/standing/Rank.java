package dev.dynasty.rpg.standing;

/** What a player has become in the eyes of the world. */
public enum Rank {
    /** Nobody in particular. */
    WANDERER(0, 4),
    /** Somebody whose sword is worth paying for. */
    SELLSWORD(50, 8),
    /** Head of a house that has sworn fealty. */
    VASSAL(200, 12),
    /** Holds a castle or a town, with walls to man and streets to mend. */
    LORD(300, 16),
    /** Wears a crown of their own, and bends the knee to nobody. */
    SOVEREIGN(400, 24);

    private final int renown;
    private final int soldiers;

    Rank(int renown, int soldiers) {
        this.renown = renown;
        this.soldiers = soldiers;
    }

    /**
     * @return renown at which the world grants it; a vassal may also be made earlier, by an oath somebody speaks for, and
     *     nobody is a lord before a crown gives them a castle or a town, nor a sovereign before they take a crown themselves
     */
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
     * @param seated whether they hold a castle or a town
     * @param crowned whether they wear a crown
     * @return the rank that makes
     */
    public static Rank of(int renown, boolean sworn, boolean seated, boolean crowned) {
        return crowned ? SOVEREIGN : sworn && seated ? LORD : sworn ? VASSAL : renown >= SELLSWORD.renown ? SELLSWORD : WANDERER;
    }

    /** @return name in the language file */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
