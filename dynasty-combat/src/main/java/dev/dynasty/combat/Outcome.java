package dev.dynasty.combat;

/**
 * What a strike did.
 *
 * @param result how it was met
 * @param health points of health lost
 * @param staggered whether the victim was thrown off balance
 */
public record Outcome(Result result, double health, boolean staggered) {
    /** Ways to meet a strike. */
    public enum Result {
        /** It passed through where the victim no longer was. */
        EVADED,
        /** It landed. */
        HIT,
        /** It landed on a raised guard. */
        BLOCKED,
        /** It was turned at the last moment, and the attacker pays for it. */
        PERFECT_BLOCK,
        /** It beat the guard down. */
        GUARD_BROKEN
    }

    /** @return whether the weapon met something, be it flesh or shield */
    public boolean connected() {
        return result != Result.EVADED;
    }
}
