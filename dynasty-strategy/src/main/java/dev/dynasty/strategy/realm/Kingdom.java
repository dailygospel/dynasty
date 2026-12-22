package dev.dynasty.strategy.realm;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;

/**
 * A realm, standing or fallen.
 *
 * @param id id
 * @param name display name
 * @param culture founding culture
 * @param rulingClan royal house
 * @param ruler current or last ruler
 * @param capital seat of the throne
 * @param treasury pence
 * @param foundedDay day it was founded
 * @param fallen whether it has been destroyed
 */
public record Kingdom(KingdomId id, String name, DynastyId culture, ClanId rulingClan, LordId ruler, SettlementId capital,
                      long treasury, long foundedDay, boolean fallen) {
    /**
     * @param pence new treasury
     * @return updated kingdom
     */
    public Kingdom withTreasury(long pence) {
        return new Kingdom(id, name, culture, rulingClan, ruler, capital, pence, foundedDay, fallen);
    }

    Kingdom withRuler(ClanId clan, LordId lord) {
        return new Kingdom(id, name, culture, clan, lord, capital, treasury, foundedDay, fallen);
    }

    Kingdom withCapital(SettlementId s) {
        return new Kingdom(id, name, culture, rulingClan, ruler, s, treasury, foundedDay, fallen);
    }

    Kingdom ended() {
        return new Kingdom(id, name, culture, rulingClan, ruler, capital, 0, foundedDay, true);
    }
}
