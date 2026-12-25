package dev.dynasty.strategy.magic;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.RegionId;
import java.util.Optional;

/**
 * A ritual somebody has begun.
 *
 * @param by crown whose magisters hold it
 * @param rite which
 * @param on crown whose land it touches; the same one unless it is a curse
 * @param region the part of its land that is touched; empty for all of it
 * @param wakes day from which it works
 * @param ends first day on which it does not any more
 */
public record Ritual(KingdomId by, String rite, KingdomId on, Optional<RegionId> region, long wakes, long ends) {
    /**
     * @param day a day
     * @return whether it works on that day
     */
    public boolean works(long day) {
        return day >= wakes && day < ends;
    }
}
