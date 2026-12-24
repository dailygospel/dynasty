package dev.dynasty.strategy.holding;

import java.util.Locale;

/** How many soldiers a lord who plays wants to pay for, as a share of what the walls have room for. */
public enum Garrison {
    /** Enough to close the gates. */
    WATCH(0.2),
    /** Enough to hold the walls for a while. */
    HALF(0.5),
    /** Every bed in the barracks is taken. */
    FULL(1);

    private final double share;

    Garrison(double share) {
        this.share = share;
    }

    /** @return share of the usual garrison */
    public double share() {
        return share;
    }

    /** @return name in language files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
