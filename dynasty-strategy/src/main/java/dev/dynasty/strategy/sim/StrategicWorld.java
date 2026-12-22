package dev.dynasty.strategy.sim;

import dev.dynasty.core.time.GameClock;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.worldgen.ContinentMap;

/** The strategic simulation of one campaign. Single-threaded: owned by the logical server thread. */
public interface StrategicWorld {
    /** @return the continent; immutable and safe on any thread */
    ContinentMap map();

    /** @return a live, read-only view of the world */
    StateView state();

    /** @return campaign time */
    GameClock clock();

    /**
     * Advances time.
     *
     * @param ticks strategic ticks (hours), at least 0
     */
    void advance(long ticks);

    /**
     * Validates and applies a command.
     *
     * @param command command
     * @return outcome
     */
    CommandResult apply(StrategicCommand command);
}
