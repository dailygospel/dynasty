package dev.dynasty.strategy.diplomacy;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.KingdomPair;
import java.util.Locale;

/**
 * Something two crowns have put their seals to.
 *
 * @param pair the two
 * @param kind what about
 * @param since day it was sealed
 * @param until day it lapses
 * @param payer who pays, if it is about silver; otherwise whoever proposed it
 * @param pence what is paid every day
 */
public record Treaty(KingdomPair pair, Kind kind, long since, long until, KingdomId payer, long pence) {
    /** What treaties can be about. */
    public enum Kind {
        /** Whoever attacks one has to deal with both. */
        ALLIANCE,
        /** Neither attacks the other. */
        PACT,
        /** Merchants of both pass each other's gates, and leave something there. */
        TRADE,
        /** One pays, so that the other stays away. */
        TRIBUTE;

        /** @return name in language files */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * @param k one of the two
     * @return the other
     */
    public KingdomId other(KingdomId k) {
        return pair.a().equals(k) ? pair.b() : pair.a();
    }

    /**
     * @param k a kingdom
     * @return whether it has sealed this
     */
    public boolean binds(KingdomId k) {
        return pair.a().equals(k) || pair.b().equals(k);
    }
}
