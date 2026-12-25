package dev.dynasty.strategy.realm;

import dev.dynasty.strategy.economy.MoneySupply;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.war.Aftermath;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.War;
import dev.dynasty.strategy.war.Scars;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.diplomacy.Envoy;
import dev.dynasty.strategy.magic.Ritual;
import dev.dynasty.strategy.diplomacy.Treaty;
import java.util.List;
import java.util.Optional;
import java.util.SortedMap;
import java.util.SortedSet;

/** Read-only view of everything that changes in the strategic world. All values are immutable records. */
public interface StateView {
    /** @return day since campaign start */
    long day();

    /** @return kingdoms, fallen ones included */
    SortedMap<KingdomId, Kingdom> kingdoms();

    /** @return clans, extinct ones included */
    SortedMap<ClanId, Clan> clans();

    /** @return nobles, the dead included */
    SortedMap<LordId, Lord> lords();

    /** @return ids of living nobles */
    SortedSet<LordId> living();

    /** @return settlements, ruins included */
    SortedMap<SettlementId, Settlement> settlements();

    /** @return kingdom relations, -100..100; a missing pair means 0 */
    SortedMap<KingdomPair, Double> relations();

    /** @return the money ledger */
    MoneySupply money();

    /** @return lords on the move, by who leads them */
    SortedMap<LordId, Party> parties();

    /** @return outlaw bands by the position of their hideout in {@code ContinentMap.pointsOfInterest()} */
    SortedMap<Integer, OutlawBand> outlaws();

    /** @return crowns at war, and those that keep a truce */
    SortedMap<KingdomPair, War> wars();

    /** @return armies in the field, by id */
    SortedMap<Integer, Host> hosts();

    /** @return battles about to be fought, by id */
    SortedMap<Integer, Battle> battles();

    /** @return what those who play have made of their holdings; settlements nobody has played have none */
    SortedMap<SettlementId, Estate> estates();

    /** @return places under siege */
    SortedMap<SettlementId, Siege> sieges();

    /** @return places whose walls are damaged */
    SortedMap<SettlementId, Scars> scars();

    /** @return how tired of war kingdoms are; a missing one is not at all */
    SortedMap<KingdomId, Double> weariness();

    /** @return what crowns have agreed on, the oldest first */
    List<Treaty> treaties();

    /** @return laws by the crown that made them, and by what they are about; crowns that made none are missing */
    SortedMap<KingdomId, SortedMap<String, String>> laws();

    /**
     * @param k a kingdom
     * @return its laws by what they are about
     */
    default SortedMap<String, String> laws(KingdomId k) {
        return laws().getOrDefault(k, java.util.Collections.emptySortedMap());
    }

    /** @return aether that houses which are played have gathered */
    SortedMap<ClanId, Double> aether();

    /** @return rituals that are being held or still work, the oldest first */
    List<Ritual> rituals();

    /** @return envoys who wait for the answer of somebody who plays, the oldest first */
    List<Envoy> envoys();

    /**
     * @param k a kingdom
     * @return whether somebody who plays wears its crown; such a crown decides nothing by itself
     */
    default boolean isPlayed(KingdomId k) {
        return clans().get(kingdoms().get(k).rulingClan()).player();
    }

    /**
     * @param a a kingdom
     * @param b another
     * @param kind what about
     * @return the treaty that is in force between them
     */
    default Optional<Treaty> treaty(KingdomId a, KingdomId b, Treaty.Kind kind) {
        return treaties().stream().filter(t -> t.kind() == kind && t.binds(a) && t.binds(b)).findFirst();
    }

    /**
     * @param k a kingdom
     * @return wars it is fighting
     */
    default List<War> warsOf(KingdomId k) {
        return wars().values().stream().filter(w -> w.open() && w.involves(k)).toList();
    }

    /**
     * @param k a kingdom
     * @return its share of all land that anybody holds, 0 to 1; a town counts for more than a village
     */
    default double share(KingdomId k) {
        int all = 0;
        int own = 0;
        for (Settlement s : settlements().values()) {
            if (!s.ruined()) {
                all += s.type().weight();
                own += kingdomOf(s).equals(k) ? s.type().weight() : 0;
            }
        }
        return own / (double) Math.max(1, all);
    }

    /** @return the last battles, oldest first */
    List<Aftermath> aftermaths();

    /**
     * @param lord somebody
     * @return whether a marshal has called them
     */
    default boolean isCalled(LordId lord) {
        return hostOf(lord).isPresent();
    }

    /**
     * @param lord somebody
     * @return the host they belong to, be it that they are still on the way to it
     */
    default Optional<Host> hostOf(LordId lord) {
        return hosts().values().stream().filter(h -> !h.garrison() && h.has(lord)).findFirst();
    }

    /** @return recorded events, oldest first */
    List<ChronicleEntry> chronicle();

    /**
     * @param s settlement
     * @return kingdom that holds it
     */
    default KingdomId kingdomOf(Settlement s) {
        return clans().get(s.owner()).kingdom();
    }

    /**
     * @param k kingdom
     * @return its standing settlements in id order
     */
    default List<Settlement> holdings(KingdomId k) {
        return settlements().values().stream().filter(s -> !s.ruined() && kingdomOf(s).equals(k)).toList();
    }

    /**
     * @param c clan
     * @return its standing settlements in id order
     */
    default List<Settlement> holdings(ClanId c) {
        return settlements().values().stream().filter(s -> !s.ruined() && s.owner().equals(c)).toList();
    }

    /**
     * @param c clan
     * @return its living members in id order
     */
    default List<Lord> members(ClanId c) {
        return living().stream().map(lords()::get).filter(l -> l.clan().equals(c)).toList();
    }

    /**
     * @param k kingdom
     * @return its living clans in id order
     */
    default List<Clan> clansOf(KingdomId k) {
        return clans().values().stream().filter(c -> !c.extinct() && c.kingdom().equals(k)).toList();
    }

    /** @return kingdoms still standing, in id order */
    default List<Kingdom> standingKingdoms() {
        return kingdoms().values().stream().filter(k -> !k.fallen()).toList();
    }
}
