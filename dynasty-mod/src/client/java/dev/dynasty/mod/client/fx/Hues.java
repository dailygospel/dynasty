package dev.dynasty.mod.client.fx;

/**
 * Colours of a school of magic, from the hottest to the last.
 *
 * @param core heart of the light
 * @param body its colour
 * @param ember what it fades to
 */
public record Hues(int core, int body, int ember) {
    /** Fire. */
    public static final Hues FIRE = new Hues(0xFFE9A8, 0xFF8A2B, 0xC22A08);
    /** Frost. */
    public static final Hues FROST = new Hues(0xEAFBFF, 0x8FD8FF, 0x2C6FD6);
    /** Healing light. */
    public static final Hues LIGHT = new Hues(0xFFFBE0, 0xFFE28A, 0xD89A2C);
    /** The bell, and everything imperial. */
    public static final Hues LEY = new Hues(0xD8F4FF, 0x54A8F0, 0x1C3FA8);

    /**
     * @param spell spell id, or a cue; empty for the powers of the vault
     * @return its colours
     */
    public static Hues of(String spell) {
        return switch (spell) {
            case "firebolt" -> FIRE;
            case "frost_lance" -> FROST;
            case "mend" -> LIGHT;
            default -> LEY;
        };
    }

    /**
     * @param clip name of a casting gesture
     * @return colours of the spell it belongs to
     */
    public static Hues gesture(String clip) {
        return switch (clip) {
            case "cast_bolt" -> FIRE;
            case "cast_lance" -> FROST;
            case "cast_mend" -> LIGHT;
            default -> LEY;
        };
    }
}
