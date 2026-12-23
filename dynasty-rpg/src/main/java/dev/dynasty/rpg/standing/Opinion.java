package dev.dynasty.rpg.standing;

import dev.dynasty.content.Trait;
import java.util.Set;

/** What a lord thinks of a player: what lies between them, seen through the lord's own character. */
public final class Opinion {
    /** How somebody feels. */
    public enum Mood {
        /** Would rather not be in the same room. */
        COLD,
        /** Polite. */
        COOL,
        /** Glad of the company. */
        WARM
    }

    private static final int FRIEND = 25;
    private static final int FOE = -15;

    private Opinion() {
    }

    /**
     * @param regard what the player did to them or for them
     * @param traits their character
     * @param honour the player's honour
     * @param renown the player's fame
     * @param sameCrown whether they serve the same crown
     * @return opinion, -100 to 100
     */
    public static int of(int regard, Set<Trait> traits, int honour, int renown, boolean sameCrown) {
        // The honourable care twice as much for a kept word; the cruel think little of it.
        double weight = traits.contains(Trait.HONOURABLE) ? 0.4 : traits.contains(Trait.CRUEL) ? 0 : 0.2;
        double fame = Math.min(10, renown / 20.0) * (traits.contains(Trait.AMBITIOUS) ? 1.5 : 1);
        return Math.clamp(Math.round(regard + weight * honour + fame + (sameCrown ? 8 : 0)), -Standing.MOST, Standing.MOST);
    }

    /**
     * @param opinion opinion, -100 to 100
     * @return the mood that puts them in
     */
    public static Mood mood(int opinion) {
        return opinion >= FRIEND ? Mood.WARM : opinion <= FOE ? Mood.COLD : Mood.COOL;
    }

    /**
     * How much a gift of coin is worth to them.
     *
     * @param traits their character
     * @param crowns how much
     * @return regard it wins
     */
    public static int gift(Set<Trait> traits, long crowns) {
        double taste = traits.contains(Trait.GREEDY) ? 1.8 : traits.contains(Trait.HONOURABLE) ? 0.5 : traits.contains(Trait.GENEROUS) ? 0.8 : 1;
        return Math.clamp(Math.round(StrictMath.sqrt(crowns) * 1.3 * taste), 1, 15);
    }
}
