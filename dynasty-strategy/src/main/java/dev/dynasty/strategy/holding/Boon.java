package dev.dynasty.strategy.holding;

import java.util.Locale;

/** What a building, a policy or a governor changes about a holding. */
public enum Boon {
    /** Added to the prosperity a holding tends towards. */
    PROSPERITY,
    /** Added to the loyalty it tends towards. */
    LOYALTY,
    /** Added to the security it tends towards. */
    SECURITY,
    /** Share by which fields, mines and herds yield more. */
    HARVEST,
    /** Share by which workshops make more. */
    CRAFT,
    /** Share by which its lord's dues grow. */
    DUES,
    /** Soldiers it can keep besides the usual garrison. */
    GARRISON,
    /** People it has room for besides the usual number. */
    ROOM,
    /** Aether it gives a day besides what the land gives. */
    AETHER;

    /** @return name in data and language files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return whether it is a share of something, shown in percent */
    public boolean isShare() {
        return this == HARVEST || this == CRAFT || this == DUES;
    }
}
