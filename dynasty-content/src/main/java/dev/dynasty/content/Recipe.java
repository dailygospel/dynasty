package dev.dynasty.content;

import dev.dynasty.core.id.DynastyId;
import java.util.List;

/**
 * A town workshop recipe producing one unit of output.
 *
 * @param id stable id
 * @param output good produced
 * @param labour worker-days per unit
 * @param inputs goods consumed per unit, ordered by good index
 */
public record Recipe(DynastyId id, Good output, double labour, List<Input> inputs) {
    /** Defensive copy. */
    public Recipe {
        inputs = List.copyOf(inputs);
    }

    /**
     * One ingredient.
     *
     * @param good the good
     * @param amount units per unit of output
     */
    public record Input(Good good, double amount) {
    }
}
