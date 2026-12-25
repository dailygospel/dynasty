package dev.dynasty.rpg.character;

/**
 * When and whom a blow strikes.
 *
 * @param foes enemies around the attacker, the victim among them
 * @param left share of their health that the victim has left
 * @param dashed whether the attacker has just dashed
 * @param distance blocks the arrow flew; anything between {@link #NEAR} and {@link #FAR} for a blade
 */
public record Moment(int foes, double left, boolean dashed, double distance) {
    /** Share of health below which somebody is nearly beaten. */
    public static final double FAILING = 1 / 3.0;
    /** Blocks from which on a shot is a long one, and up to which it is hardly one at all. */
    public static final double FAR = 24;
    /** See {@link #FAR}. */
    public static final double NEAR = 7;
    /** Further enemies that make a crowd; more of them make no difference. */
    static final int CROWD = 5;
    /** Neither near nor far. */
    public static final double ARM = 12;
}
