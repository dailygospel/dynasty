package dev.dynasty.strategy.diplomacy;

import java.util.Comparator;
import java.util.List;

/**
 * What a crown makes of a proposal.
 *
 * @param utility how much it is in favour; it agrees from 0 upwards
 * @param reasons what speaks for and against it, the weightiest first
 */
public record Evaluation(double utility, List<Reason> reasons) {
    /**
     * One thing that was considered.
     *
     * @param motive what
     * @param weight how much it counts; negative if against
     */
    public record Reason(Motive motive, double weight) {
    }

    /** Sorted defensive copy without what did not matter. */
    public Evaluation {
        reasons = reasons.stream().filter(r -> Math.abs(r.weight) >= 0.04)
                .sorted(Comparator.comparingDouble((Reason r) -> -Math.abs(r.weight)).thenComparing(Reason::motive)).toList();
    }

    /** @return whether the crown agrees */
    public boolean accepts() {
        return utility >= 0;
    }
}
