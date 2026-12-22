package dev.dynasty.combat;

import dev.dynasty.combat.anim.Clip;
import java.util.List;

/**
 * Everything a family of weapons can do.
 *
 * @param id name in the data
 * @param stance how the fighter stands ready
 * @param block how it holds its guard
 * @param sweeps light attacks from standing or circling, one after the other
 * @param advance light attack while moving forward
 * @param retreat light attack while moving back
 * @param heavy heavy attack
 */
public record Moveset(String id, Clip stance, Clip block, List<Move> sweeps, Move advance, Move retreat, Move heavy) {
    /** Defensive copy. */
    public Moveset {
        sweeps = List.copyOf(sweeps);
    }

    /**
     * @param direction where the attacker is moving
     * @param step how many blows of the combination have already landed or missed
     * @return the light attack to use
     */
    public Move light(Direction direction, int step) {
        return switch (direction) {
            case FORWARD -> advance;
            case BACK -> retreat;
            // Circling left opens with the blow that comes from the left.
            case LEFT -> sweeps.get((step + 1) % sweeps.size());
            default -> sweeps.get(step % sweeps.size());
        };
    }
}
