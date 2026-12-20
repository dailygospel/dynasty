package dev.dynasty.core.time;

/** The authoritative clock, owned by the strategic simulation. Only moves forward. */
public final class MutableGameClock implements GameClock {
    private long tick;

    /**
     * Creates a clock.
     *
     * @param startTick initial tick, non-negative
     */
    public MutableGameClock(long startTick) {
        if (startTick < 0) {
            throw new IllegalArgumentException("startTick < 0");
        }
        this.tick = startTick;
    }

    @Override
    public long tick() {
        return tick;
    }

    /**
     * Advances by one tick.
     *
     * @return the new tick
     */
    public long advance() {
        return ++tick;
    }
}
