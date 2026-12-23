package dev.dynasty.terrain.people;

import dev.dynasty.terrain.Spot;
import java.util.Optional;

/**
 * Somewhere to be and something to do there.
 *
 * @param spot where
 * @param ladder foot of the ladder that leads there, if one cannot simply walk
 * @param clip animation of the pastime; empty to just stand
 * @param rest whether the body leaves its feet: sitting or lying
 */
public record Stop(Spot spot, Optional<Spot> ladder, String clip, Rest rest) {
    /** How a body is held. */
    public enum Rest {
        /** On its feet. */
        STAND,
        /** On a chair in the same block. */
        SIT,
        /** On the bed whose foot is in the same block. */
        LIE
    }

    static Stop stand(Spot spot, String clip) {
        return new Stop(spot, Optional.empty(), clip, Rest.STAND);
    }

    Stop with(String other) {
        return new Stop(spot, ladder, other, rest);
    }
}
