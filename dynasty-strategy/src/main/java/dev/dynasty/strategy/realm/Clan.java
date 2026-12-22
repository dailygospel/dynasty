package dev.dynasty.strategy.realm;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;

/**
 * A noble house.
 *
 * @param id id
 * @param name house name
 * @param culture culture
 * @param kingdom realm it serves
 * @param head head of the house; the last one if extinct
 * @param treasury pence
 * @param renown fame, 0..1000
 * @param extinct whether the line has ended
 */
public record Clan(ClanId id, String name, DynastyId culture, KingdomId kingdom, LordId head, long treasury, int renown,
                   boolean extinct) {
    /**
     * @param pence new treasury
     * @return updated clan
     */
    public Clan withTreasury(long pence) {
        return new Clan(id, name, culture, kingdom, head, pence, renown, extinct);
    }

    Clan withHead(LordId h) {
        return new Clan(id, name, culture, kingdom, h, treasury, renown, extinct);
    }

    Clan withKingdom(KingdomId k) {
        return new Clan(id, name, culture, k, head, treasury, renown, extinct);
    }

    Clan withRenown(int r) {
        return new Clan(id, name, culture, kingdom, head, treasury, Math.clamp(r, 0, 1000), extinct);
    }

    Clan ended() {
        return new Clan(id, name, culture, kingdom, head, 0, renown, true);
    }
}
