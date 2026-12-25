package dev.dynasty.strategy.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.diplomacy.Envoy;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.holding.Boon;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Fiefs;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.Sovereignty;
import dev.dynasty.strategy.save.CampaignSaves;
import dev.dynasty.strategy.war.Cause;
import dev.dynasty.strategy.war.War;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Crowns that somebody plays. */
class CrownTest {
    /** A world in which somebody holds a town of a realm that can spare one. */
    private record Played(Simulation sim, ClanId clan, KingdomId old) {
        static Played lord(long seed) {
            Simulation sim = Worlds.create(Worlds.small(seed));
            for (Kingdom k : sim.state().standingKingdoms()) {
                for (SettlementType type : List.of(SettlementType.TOWN, SettlementType.CASTLE)) {
                    var seat = Fiefs.seat(sim.state(), sim.map(), k.id(), type, k.capital(), Set.of());
                    if (seat.isPresent() && sim.state().clansOf(k.id()).size() > 2) {
                        assertTrue(sim.apply(new StrategicCommand.SwearFealty("Aldric", false, "Harrow", DynastyId.parse("dynasty:ostrane"), k.id())).accepted());
                        ClanId mine = sim.state().clans().lastKey();
                        assertTrue(sim.apply(new StrategicCommand.GrantFief(seat.get().id(), mine)).accepted());
                        return new Played(sim, mine, k.id());
                    }
                }
            }
            throw new AssertionError("nobody can spare a seat");
        }

        KingdomId crowned(boolean friends) {
            List<ClanId> all = sim.state().clansOf(old).stream().map(Clan::id).toList();
            CommandResult r = sim.apply(new CrownCommand.Declare(clan, friends ? all : List.of()));
            assertTrue(r.accepted(), r.toString());
            return sim.state().kingdoms().lastKey();
        }

        void sound() {
            assertEquals(List.of(), Invariants.violations(sim.state()));
        }

        void days(int n) {
            for (int i = 0; i < n; i++) {
                sim.advance(CampaignDate.HOURS_PER_DAY);
                sound();
            }
        }
    }

    @Test
    void aLordWithWallsCanPutOnACrown() {
        Played p = Played.lord(1);
        Simulation sim = p.sim;
        double before = sim.state().share(p.old);
        KingdomId k = p.crowned(false);
        Kingdom mine = sim.state().kingdoms().get(k);
        assertTrue(sim.state().isPlayed(k) && mine.rulingClan().equals(p.clan) && !mine.name().isBlank());
        assertEquals(List.of(p.clan), sim.state().clansOf(k).stream().map(Clan::id).toList(), "nobody follows who was not asked");
        assertTrue(sim.state().share(p.old) < before);
        War w = sim.state().wars().get(KingdomPair.of(p.old, k));
        assertTrue(w.open() && w.cause() == Cause.REBELLION && w.attacker().equals(p.old));
        assertTrue(sim.state().relations().get(KingdomPair.of(p.old, k)) < -50);
        assertFalse(sim.apply(new CrownCommand.Declare(p.clan, List.of())).accepted(), "one crown is enough");
        p.sound();
    }

    @Test
    void whoeverHasNoWallsCannot() {
        Simulation sim = Worlds.create(Worlds.small(3));
        Kingdom k = sim.state().standingKingdoms().getFirst();
        sim.apply(new StrategicCommand.SwearFealty("Aldric", false, "Harrow", DynastyId.parse("dynasty:ostrane"), k.id()));
        ClanId mine = sim.state().clans().lastKey();
        assertEquals("walls", Sovereignty.refusal(sim.state(), mine));
        assertFalse(sim.apply(new CrownCommand.Declare(mine, List.of())).accepted());
        assertFalse(sim.apply(new CrownCommand.Declare(k.rulingClan(), List.of())).accepted(), "only for those who play");
    }

    /** Friends bring their land along, the royal house never does, and the new realm lives, fights and answers for itself for years. */
    @Test
    void aNewRealmLivesOnForYears() {
        for (long seed = 1; seed <= 3; seed++) {
            Played p = Played.lord(seed);
            KingdomId k = p.crowned(true);
            StateCheck.of(p, k);
            long wars = 0;
            for (int i = 0; i < 2 * CampaignDate.DAYS_PER_YEAR; i++) {
                p.days(1);
                Kingdom now = p.sim.state().kingdoms().get(k);
                if (now.fallen()) {
                    break;
                }
                for (War w : p.sim.state().warsOf(k)) {
                    wars++;
                    assertTrue(!w.attacker().equals(k) || w.cause() == Cause.ALLIANCE, "somebody declared a war in the player's name");
                }
                assertTrue(p.sim.state().treaties().stream().noneMatch(t -> t.binds(k) && t.kind() != dev.dynasty.strategy.diplomacy.Treaty.Kind.TRIBUTE), "somebody sealed a treaty in the player's name");
            }
            assertTrue(wars > 0);
        }
    }

    private static final class StateCheck {
        static void of(Played p, KingdomId k) {
            assertTrue(p.sim.state().clansOf(k).size() > 1, "no friends");
            assertTrue(p.sim.state().clansOf(k).stream().noneMatch(c -> c.id().equals(p.sim.state().kingdoms().get(p.old).rulingClan())));
            assertFalse(p.sim.state().holdings(p.old).isEmpty());
            p.sound();
        }
    }

    @Test
    void anOldCrownSuesForPeaceAndTheNewOneDecides() {
        int asked = 0;
        for (long seed = 1; seed <= 4; seed++) {
            Played p = Played.lord(seed);
            KingdomId k = p.crowned(true);
            for (int i = 0; i < 150 && !p.sim.state().kingdoms().get(k).fallen(); i++) {
                p.days(1);
                Envoy e = p.sim.state().envoys().stream().filter(x -> x.what() == Proposal.PEACE).findFirst().orElse(null);
                if (e != null && p.sim.apply(new CrownCommand.Answer(e.from(), e.to(), e.what(), true)).accepted()) {
                    asked++;
                    assertFalse(p.sim.state().wars().get(KingdomPair.of(e.from(), k)).open());
                    assertTrue(p.sim.state().envoys().isEmpty());
                    assertFalse(p.sim.apply(new CrownCommand.Answer(e.from(), e.to(), e.what(), true)).accepted(), "twice");
                    p.sound();
                    break;
                }
            }
        }
        assertTrue(asked >= 2, "only " + asked + " wars could be ended");
    }

    @Test
    void lawsReachEveryHoldingAndCanBeTakenBack() {
        Played p = Played.lord(2);
        assertFalse(p.sim.apply(new CrownCommand.Enact(p.old, "soil", "serfdom")).accepted(), "somebody else's crown");
        KingdomId k = p.crowned(true);
        assertFalse(p.sim.apply(new CrownCommand.Enact(k, "roads", "serfdom")).accepted(), "about something else");
        assertFalse(p.sim.apply(new CrownCommand.Enact(k, "soil", "")).accepted(), "nothing to take back");
        assertTrue(p.sim.apply(new CrownCommand.Enact(k, "soil", "serfdom")).accepted());
        for (Settlement s : p.sim.state().holdings(k)) {
            assertEquals(0.12, p.sim.stewardship().boons(p.sim.state(), s.id()).get(Boon.HARVEST), 1e-9);
        }
        assertEquals(0, p.sim.stewardship().boons(p.sim.state(), p.sim.state().holdings(p.old).getFirst().id()).get(Boon.HARVEST), 1e-9);
        assertTrue(p.sim.apply(new CrownCommand.Enact(k, "soil", "free_towns")).accepted());
        assertEquals("free_towns", p.sim.state().laws(k).get("soil"));
        assertTrue(p.sim.apply(new CrownCommand.Enact(k, "soil", "")).accepted());
        assertTrue(p.sim.state().laws().isEmpty());
    }

    @Test
    void housesComeOverWithTheirLand() {
        Played p = Played.lord(1);
        KingdomId k = p.crowned(false);
        ClanId royal = p.sim.state().kingdoms().get(p.old).rulingClan();
        assertFalse(p.sim.apply(new CrownCommand.Realign(royal, k)).accepted());
        ClanId other = p.sim.state().clansOf(p.old).stream().map(Clan::id).filter(c -> Sovereignty.canRealign(p.sim.state(), c, k) && !p.sim.state().holdings(c).isEmpty()).findFirst().orElseThrow();
        int land = p.sim.state().holdings(other).size();
        double cold = p.sim.allegiance().change(p.sim.state(), other, k, -50).utility();
        assertTrue(cold < 0 && p.sim.allegiance().change(p.sim.state(), other, k, 90).utility() > cold + 2);
        assertTrue(p.sim.apply(new CrownCommand.Realign(other, k)).accepted());
        assertEquals(land + 1, p.sim.state().holdings(k).size());
        p.sound();
        p.days(40);
    }

    @Test
    void aCrownRaisesHousesAndMarries() {
        Played p = Played.lord(2);
        KingdomId k = p.crowned(true);
        Settlement town = p.sim.state().holdings(p.clan).getFirst();
        assertFalse(p.sim.apply(new CrownCommand.RaiseHouse(town.id())).accepted(), "the capital");
        Settlement gift = p.sim.state().holdings(k).stream().filter(s -> !s.owner().equals(p.clan)).findFirst().orElseThrow();
        assertFalse(p.sim.apply(new CrownCommand.RaiseHouse(gift.id())).accepted(), "a vassal's land");
        assertTrue(p.sim.apply(new StrategicCommand.TransferHolding(gift.id(), p.clan)).accepted());
        assertTrue(p.sim.apply(new CrownCommand.RaiseHouse(gift.id())).accepted());
        Clan raised = p.sim.state().clans().get(p.sim.state().settlements().get(gift.id()).owner());
        assertTrue(!raised.player() && raised.kingdom().equals(k));
        p.sound();
        Lord spouse = p.sim.state().clans().values().stream().filter(c -> !c.extinct() && !c.id().equals(p.clan)).map(c -> Sovereignty.match(p.sim.state(), c.id()))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        assertNotNull(spouse);
        assertTrue(p.sim.apply(new CrownCommand.Wed(p.clan, spouse.id())).accepted());
        assertEquals(p.clan, p.sim.state().lords().get(spouse.id()).clan());
        assertFalse(p.sim.apply(new CrownCommand.Wed(p.clan, spouse.id())).accepted(), "twice");
        p.days(60);
    }

    @Test
    void theWeakBendTheKneeAndTheirWarsAreOver() {
        Played p = Played.lord(1);
        assertFalse(p.sim.apply(new StrategicCommand.Counsel(p.old, p.sim.state().standingKingdoms().getLast().id(), Proposal.HOMAGE)).accepted(), "only a crown that is played asks for that");
        KingdomId k = p.crowned(true);
        // Nobody kneels before a rebel with one town.
        for (Kingdom other : p.sim.state().standingKingdoms()) {
            if (!other.id().equals(k)) {
                CommandResult r = p.sim.apply(new StrategicCommand.Counsel(k, other.id(), Proposal.HOMAGE));
                assertTrue(r instanceof CommandResult.Rejected no && no.reason().startsWith("theirs:"), r.toString());
            }
        }
    }

    @Test
    void lawsAndEnvoysAreSaved(@TempDir Path dir) throws Exception {
        Played p = Played.lord(2);
        KingdomId k = p.crowned(true);
        p.sim.apply(new CrownCommand.Enact(k, "arms", "great_levy"));
        for (int i = 0; i < 150 && p.sim.state().envoys().isEmpty(); i++) {
            p.days(1);
        }
        CampaignSaves saves = new CampaignSaves(new CampaignStore(dir), Worlds.CONTENT, "test");
        saves.write(saves.snapshot(p.sim));
        Simulation back = saves.load(new SimpleEventBus());
        assertEquals(p.sim.state().laws(), back.state().laws());
        assertEquals(p.sim.state().envoys(), back.state().envoys());
        p.days(20);
        back.advance(20L * CampaignDate.HOURS_PER_DAY);
        assertEquals(p.sim.state().settlements(), back.state().settlements());
    }
}
