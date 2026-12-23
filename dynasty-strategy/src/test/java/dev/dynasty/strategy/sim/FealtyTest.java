package dev.dynasty.strategy.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Fiefs;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FealtyTest {
    private static Clan swear(Simulation sim, Kingdom k) {
        assertTrue(sim.apply(new StrategicCommand.SwearFealty("Aldric", false, "Harrow", DynastyId.parse("dynasty:ostrane"), k.id())).accepted());
        return sim.state().clans().get(sim.state().clans().lastKey());
    }

    private static Settlement enfeoff(Simulation sim, Clan c) {
        Settlement seat = sim.state().settlements().get(sim.state().kingdoms().get(c.kingdom()).capital());
        Settlement s = Fiefs.village(sim.state(), sim.map(), c.kingdom(), seat.id(), seat.id()).orElseThrow();
        assertTrue(sim.apply(new StrategicCommand.GrantFief(s.id(), c.id())).accepted());
        return sim.state().settlements().get(s.id());
    }

    /** A house that is played lives in the world like any other, for years, and the world leaves its people alone. */
    @Test
    void aPlayedHouseHoldsItsVillageForYears() {
        for (long seed = 1; seed <= 3; seed++) {
            Simulation sim = Worlds.create(Worlds.small(seed));
            Clan mine = swear(sim, sim.state().standingKingdoms().get(0));
            Settlement village = enfeoff(sim, mine);
            assertEquals(SettlementType.VILLAGE, village.type());
            for (int day = 0; day < 3 * CampaignDate.DAYS_PER_YEAR; day++) {
                sim.advance(CampaignDate.HOURS_PER_DAY);
                assertEquals(List.of(), Invariants.violations(sim.state()), "seed " + seed + " day " + day);
            }
            Clan now = sim.state().clans().get(mine.id());
            assertEquals(mine.head(), now.head());
            assertTrue(sim.state().lords().get(now.head()).alive() && sim.state().lords().get(now.head()).spouse().isEmpty());
            assertFalse(sim.state().parties().containsKey(now.head()), "the player rides for themselves");
            assertTrue(now.treasury() > 0, "taxes gather in the chest");
            long coin = now.treasury();
            assertFalse(sim.apply(new StrategicCommand.DrawIncome(mine.id(), coin + 1)).accepted());
            assertTrue(sim.apply(new StrategicCommand.DrawIncome(mine.id(), coin)).accepted());
            assertEquals(List.of(), Invariants.violations(sim.state()));
        }
    }

    @Test
    void breakingAnOathCostsTheLand() {
        Simulation sim = Worlds.create(Worlds.small(3));
        Kingdom first = sim.state().standingKingdoms().get(0);
        Kingdom second = sim.state().standingKingdoms().get(1);
        Clan mine = swear(sim, first);
        Settlement village = enfeoff(sim, mine);
        assertFalse(sim.apply(new StrategicCommand.ChangeFealty(mine.id(), first.id())).accepted());
        assertTrue(sim.apply(new StrategicCommand.ChangeFealty(mine.id(), second.id())).accepted());
        assertTrue(sim.state().holdings(mine.id()).isEmpty());
        assertEquals(first.id(), sim.state().kingdomOf(sim.state().settlements().get(village.id())));
        assertEquals(second.id(), sim.state().clans().get(mine.id()).kingdom());
        assertFalse(sim.apply(new StrategicCommand.GrantFief(village.id(), mine.id())).accepted(), "another realm's land");
        ClanId noble = sim.state().clansOf(first.id()).get(0).id();
        assertFalse(sim.apply(new StrategicCommand.ChangeFealty(noble, second.id())).accepted(), "only for those who play");
        assertFalse(sim.apply(new StrategicCommand.DrawIncome(noble, 1)).accepted());
        List<ChronicleKind> told = sim.state().chronicle().stream().map(e -> e.kind()).toList();
        assertTrue(told.containsAll(List.of(ChronicleKind.FEALTY_SWORN, ChronicleKind.FIEF_GRANTED, ChronicleKind.FEALTY_BROKEN)));
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }

    @Test
    void crownsPayOnlyWhatTheyHave() {
        Simulation sim = Worlds.create(Worlds.small(3));
        Kingdom k = sim.state().standingKingdoms().get(0);
        assertTrue(sim.apply(new StrategicCommand.PaySword(k.id(), 100)).accepted());
        assertEquals(k.treasury() - 100, sim.state().kingdoms().get(k.id()).treasury());
        assertFalse(sim.apply(new StrategicCommand.PaySword(k.id(), Long.MAX_VALUE / 4)).accepted());
        assertEquals(List.of(), Invariants.violations(sim.state()));
    }

    /**
     * Nobody is made landless so that a newcomer can have a village: a crown gives one whenever some house holds a village
     * and more besides. A few small realms have none to give, and their lords say so before anybody kneels.
     */
    @Test
    void fiefsAreTakenFromThoseWhoHaveMore() {
        int found = 0;
        int crowns = 0;
        for (long seed = 1; seed <= 3; seed++) {
            Simulation sim = Worlds.create(CampaignSettings.standard(seed));
            for (Kingdom k : sim.state().standingKingdoms()) {
                crowns++;
                Optional<Settlement> s = Fiefs.village(sim.state(), sim.map(), k.id(), k.capital(), k.capital());
                boolean spare = sim.state().clansOf(k.id()).stream().map(c -> sim.state().holdings(c.id()))
                        .anyMatch(l -> l.size() > 1 && l.stream().anyMatch(h -> h.type() == SettlementType.VILLAGE));
                assertEquals(spare, s.isPresent(), k.name());
                found += spare ? 1 : 0;
            }
        }
        assertTrue(found * 4 >= crowns * 3, found + " of " + crowns);
    }

    /** A village feeds a lord and a few soldiers. It does not make anybody rich in a week. */
    @Test
    void aVillagePaysItsLordAModestIncome() {
        for (long seed = 1; seed <= 3; seed++) {
            Simulation sim = Worlds.create(CampaignSettings.standard(seed));
            Kingdom k = sim.state().standingKingdoms().stream()
                    .filter(c -> Fiefs.village(sim.state(), sim.map(), c.id(), c.capital(), c.capital()).isPresent()).findFirst().orElseThrow();
            Clan mine = swear(sim, k);
            enfeoff(sim, mine);
            sim.advance(28L * CampaignDate.HOURS_PER_DAY);
            long perDay = sim.state().clans().get(mine.id()).treasury() / 28;
            assertTrue(perDay > 100 && perDay < 1000, "seed " + seed + ": " + perDay + " pence a day");
            assertEquals(List.of(), Invariants.violations(sim.state()));
        }
    }
}
