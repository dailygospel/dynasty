package dev.dynasty.rpg.character;

/** Skills grow by use. A skill grows faster the higher its governing attribute is. */
public enum Skill {
    /** Swords, falchions and the like. */
    ONE_HANDED(Attribute.MIGHT),
    /** Greatswords and long axes. */
    TWO_HANDED(Attribute.MIGHT),
    /** Taking blows on a shield or blade. */
    SHIELD(Attribute.ENDURANCE),
    /** Bows. */
    ARCHERY(Attribute.FINESSE),
    /** Raw elemental force. */
    EVOCATION(Attribute.INTELLECT),
    /** Mending flesh. */
    RESTORATION(Attribute.WILL);

    /** Highest a skill can reach. */
    public static final double MOST = 300;
    /** First perk: one of two. */
    public static final int FIRST_NODE = 25;
    /** Second perk: whichever was passed over. */
    public static final int SECOND_NODE = 50;

    private final Attribute governor;

    Skill(Attribute governor) {
        this.governor = governor;
    }

    /** @return the attribute that speeds up learning */
    public Attribute governor() {
        return governor;
    }

    /** @return name in data and text keys */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * How much use it takes to rise by one point. A clean light hit is one use.
     *
     * @param at current value
     * @return uses
     */
    public static double cost(double at) {
        return 3 + 0.28 * at;
    }
}
