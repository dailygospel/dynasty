package dev.dynasty.core.time;

/** Read-only view of strategic time. */
public interface GameClock {
    /** @return strategic ticks (hours) since campaign start */
    long tick();

    /** @return the current calendar date */
    default CampaignDate date() {
        return CampaignDate.fromTick(tick());
    }
}
