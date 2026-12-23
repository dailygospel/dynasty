package dev.dynasty.rpg.character;

/** What a person is born with and slowly hones. Each runs from 1 to {@link #MOST}. */
public enum Attribute {
    /** Weight behind a blow. */
    MIGHT,
    /** Quick hands and a sure eye. */
    FINESSE,
    /** Staying power. */
    ENDURANCE,
    /** Grasp of the ley. */
    INTELLECT,
    /** Calm under pressure. */
    WILL,
    /** What makes others listen. */
    PRESENCE;

    /** What everyone starts from. */
    public static final int ORDINARY = 3;
    /** Nobody rises beyond this. */
    public static final int MOST = 10;

    /** @return name in data and text keys */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
