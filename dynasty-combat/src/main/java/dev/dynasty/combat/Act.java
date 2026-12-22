package dev.dynasty.combat;

/** What a fighter is doing. */
public enum Act {
    /** Free to act. */
    READY,
    /** Free to act, with the guard up. */
    GUARD,
    /** Swinging a weapon, from the first twitch to the end of the recovery. */
    STRIKE,
    /** Dashing out of the way. */
    DODGE,
    /** Drawing a bow. */
    DRAW,
    /** The moment after loosing. */
    LOOSE,
    /** Thrown off balance. */
    STAGGER,
    /** Thrown wide open: a broken guard or a turned blow. */
    REEL,
    /** Shaping a spell. */
    CAST
}
