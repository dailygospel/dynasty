package dev.dynasty.mod.client.fx;

/**
 * Colours of a kind of magic, from the hottest to the last.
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
    /** Lightning. */
    public static final Hues STORM = new Hues(0xF6F0FF, 0xA896FF, 0x4A2CC8);
    /** What falls from the sky. */
    public static final Hues STAR = new Hues(0xFFF4D6, 0xFFA850, 0xA0308C);
    /** Wards, runes and mirrors. */
    public static final Hues WARD = new Hues(0xE6FDFF, 0x62DCEC, 0x16749C);
    /** Stone and earth. */
    public static final Hues STONE = new Hues(0xFFEFCC, 0xD8A862, 0x74481E);
    /** The wind under a leap. */
    public static final Hues WIND = new Hues(0xF4FFF6, 0xAEEFC8, 0x3E9A78);
    /** Spirits that come when they are called. */
    public static final Hues SPIRIT = new Hues(0xE4FFF6, 0x74EACA, 0x1A7484);
    /** The dead who are called back. */
    public static final Hues GRAVE = new Hues(0xEAFFD2, 0x9EDC6A, 0x2E5E34);
    /** What drinks blood. */
    public static final Hues BLOOD = new Hues(0xFFE0DC, 0xE84A54, 0x7A0E22);
    /** A mirror. */
    public static final Hues SILVER = new Hues(0xFFFFFF, 0xD2DEF2, 0x7C86BC);

    /**
     * @param spell spell id, a cue, or the name of a place under the land; empty for the powers of the drowned vault
     * @return its colours
     */
    public static Hues of(String spell) {
        return switch (spell) {
            case "firebolt" -> FIRE;
            case "frost_lance" -> FROST;
            case "mend", "cleanse", "radiant_burst" -> LIGHT;
            case "chain_lightning" -> STORM;
            case "starfall" -> STAR;
            case "ward", "runic_trap", "rite_ward" -> WARD;
            case "rite_bounty" -> LIGHT;
            case "rite_blight" -> GRAVE;
            case "mirror" -> SILVER;
            case "stoneflesh", "earthshape" -> STONE;
            case "leap" -> WIND;
            case "bound_blade", "wolf_spirit" -> SPIRIT;
            case "thrall", "briar", "evergreen" -> GRAVE;
            case "emberbrand" -> FIRE;
            case "rimebrand" -> FROST;
            case "stormbrand" -> STORM;
            case "thirst" -> BLOOD;
            case "clear_edge" -> SPIRIT;
            case "aegis" -> WARD;
            case "ironbound" -> STONE;
            case "featherweave" -> WIND;
            case "hearthlight" -> LIGHT;
            case "clear_mind" -> SILVER;
            case "ash" -> FIRE;
            case "barrow" -> SPIRIT;
            case "blight" -> GRAVE;
            case "troll" -> STONE;
            case "star" -> STORM;
            case "candle" -> LIGHT;
            default -> LEY;
        };
    }

    /** @return whether it burns, and so may be shown with flames */
    boolean isHot() {
        return this == FIRE || this == STAR || this == LEY;
    }
}
