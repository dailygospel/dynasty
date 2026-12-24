package dev.dynasty.strategy.holding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Fiefs;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.Skills;
import dev.dynasty.strategy.save.CampaignSaves;
import dev.dynasty.strategy.sim.CommandResult;
import dev.dynasty.strategy.sim.HoldingCommand;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StewardshipTest {
    private static final Box SITE = new Box(0, 60, 0, 10, 70, 10);

    @TempDir
    Path dir;

    /** A campaign in which somebody holds land of one kind. */
    private record Seat(Simulation sim, Clan house, SettlementId at) {
        static Seat take(long seed, SettlementType type, long coin) {
            Simulation sim = Worlds.create(CampaignSettings.standard(seed));
            for (Kingdom k : sim.state().standingKingdoms()) {
                Optional<Settlement> s = type == SettlementType.VILLAGE ? Fiefs.village(sim.state(), sim.map(), k.id(), k.capital(), k.capital())
                        : Fiefs.seat(sim.state(), sim.map(), k.id(), type, k.capital(), java.util.Set.of());
                if (s.isPresent()) {
                    assertTrue(sim.apply(new StrategicCommand.SwearFealty("Aldric", false, "Harrow", DynastyId.parse("dynasty:ostrane"), k.id())).accepted());
                    Clan c = sim.state().clans().get(sim.state().clans().lastKey());
                    assertTrue(sim.apply(new StrategicCommand.GrantFief(s.get().id(), c.id())).accepted());
                    if (coin > 0) {
                        assertTrue(sim.apply(new StrategicCommand.FillChest(c.id(), coin)).accepted());
                    }
                    return new Seat(sim, c, s.get().id());
                }
            }
            throw new AssertionError("nobody has a " + type + " to spare");
        }

        Estate estate() {
            return sim.state().estates().get(at);
        }

        Settlement place() {
            return sim.state().settlements().get(at);
        }

        long chest() {
            return sim.state().clans().get(house.id()).treasury();
        }

        String no(HoldingCommand c) {
            return sim.apply(c) instanceof CommandResult.Rejected r ? r.reason() : "";
        }

        void sound() {
            assertEquals(List.of(), Invariants.violations(sim.state()));
        }
    }

    @Test
    void buildersTakeCoinAndTimeAndLeaveASmithy() {
        Seat s = Seat.take(1, SettlementType.VILLAGE, 200_000);
        BuildingType smithy = s.sim.stewardship().rules().buildings().get("smithy");
        Quote q = s.sim.stewardship().quote(s.sim.state(), s.at, smithy, "village/smithy", 4);
        assertEquals(java.util.Map.of(), q.lacking());
        HoldingCommand.Raise raise = new HoldingCommand.Raise(s.at, "smithy", "village/smithy", SITE, 0, 4);
        assertEquals("", s.no(raise));
        assertEquals(200_000 - q.total(), s.chest());
        s.sound();
        assertEquals("most", s.no(raise), "one smithy is enough for a village");
        assertFalse(s.estate().has("smithy"));
        assertEquals(Boons.NONE, s.sim.stewardship().boons(s.sim.state(), s.at));
        s.sim.advance(q.hours() - 1);
        assertFalse(s.estate().has("smithy"));
        s.sim.advance(1);
        assertTrue(s.estate().has("smithy"));
        assertTrue(s.sim.stewardship().boons(s.sim.state(), s.at).get(Boon.CRAFT) > 0);
        assertTrue(s.estate().tidings().stream().anyMatch(t -> t.kind() == Tidings.Kind.BUILT));
    }

    /** What the roadmap asks of the milestone: built by hand or by builders, it counts; broken, it does not. */
    @Test
    void aBuildingChangesAPlaceForAsLongAsItStands() {
        for (boolean byHand : new boolean[] {true, false}) {
            Seat with = Seat.take(2, SettlementType.VILLAGE, 300_000);
            Seat without = Seat.take(2, SettlementType.VILLAGE, 300_000);
            assertEquals("", with.no(byHand ? new HoldingCommand.Register(with.at, "chapel", SITE)
                    : new HoldingCommand.Raise(with.at, "chapel", "village/chapel", SITE, 1, 6)));
            with.sim.advance(40L * CampaignDate.HOURS_PER_DAY);
            without.sim.advance(40L * CampaignDate.HOURS_PER_DAY);
            // Events fall on the same days in both, because they come from the same seed; compare what each tends towards.
            assertEquals(6, with.sim.stewardship().boons(with.sim.state(), with.at).get(Boon.LOYALTY));
            assertNotEquals(without.place().loyalty(), with.place().loyalty());
            int id = with.estate().buildings().get(0).id();
            assertEquals("", with.no(new HoldingCommand.Inspect(with.at, id, false)));
            assertEquals(0, with.sim.stewardship().boons(with.sim.state(), with.at).get(Boon.LOYALTY));
            assertEquals("", with.no(new HoldingCommand.Inspect(with.at, id, true)));
            assertEquals(6, with.sim.stewardship().boons(with.sim.state(), with.at).get(Boon.LOYALTY));
            with.sound();
        }
    }

    @Test
    void whatCannotBeBuiltIsRefused() {
        Seat s = Seat.take(1, SettlementType.VILLAGE, 0);
        assertEquals("coin", s.no(new HoldingCommand.Raise(s.at, "well", "village/well", SITE, 0, 4)));
        assertEquals("kind", s.no(new HoldingCommand.Register(s.at, "guild", SITE)), "guilds belong in towns");
        assertEquals("kind", s.no(new HoldingCommand.Register(s.at, "palace", SITE)));
        s.sim.apply(new StrategicCommand.FillChest(s.house.id(), 500_000));
        assertEquals("plan", s.no(new HoldingCommand.Raise(s.at, "well", "castle/keep", SITE, 0, 4)));
        assertEquals("plan", s.no(new HoldingCommand.Raise(s.at, "well", "village/well", SITE, 0, 400)));
        assertEquals("", s.no(new HoldingCommand.Register(s.at, "well", SITE)));
        assertEquals("overlap", s.no(new HoldingCommand.Register(s.at, "smithy", new Box(10, 65, 10, 20, 70, 20))));
        SettlementId other = s.sim.state().settlements().values().stream().filter(x -> !x.owner().equals(s.house.id()) && !x.ruined()).findFirst().orElseThrow().id();
        assertEquals("owner", s.no(new HoldingCommand.Register(other, "well", SITE)));
        assertEquals("owner", s.no(new HoldingCommand.Order(other, Policy.FESTIVALS, true)));
        s.sound();
    }

    @Test
    void materialsFromTheStoresNeedNotBeBought() {
        Seat s = Seat.take(1, SettlementType.VILLAGE, 200_000);
        BuildingType barn = s.sim.stewardship().rules().buildings().get("farm");
        Quote bought = s.sim.stewardship().quote(s.sim.state(), s.at, barn, "village/barn", 4);
        for (String g : List.of("timber", "stone", "tools")) {
            assertEquals("", s.no(new HoldingCommand.Store(s.at, DynastyId.parse("dynasty:" + g), 20)));
        }
        Quote q = s.sim.stewardship().quote(s.sim.state(), s.at, barn, "village/barn", 4);
        assertTrue(bought.materials() > 0);
        assertEquals(0, q.materials());
        assertEquals("", s.no(new HoldingCommand.Raise(s.at, "farm", "village/barn", SITE, 0, 4)));
        assertEquals(200_000 - q.wages(), s.chest());
        assertEquals(4, s.estate().stores().get(Worlds.CONTENT.good(DynastyId.parse("dynasty:timber")).orElseThrow()));
    }

    @Test
    void policiesAndGovernorsShowInThePlace() {
        Seat calm = Seat.take(3, SettlementType.VILLAGE, 400_000);
        Seat strict = Seat.take(3, SettlementType.VILLAGE, 400_000);
        assertEquals("", strict.no(new HoldingCommand.Order(strict.at, Policy.CONSCRIPTION, true)));
        assertEquals("", strict.no(new HoldingCommand.Order(strict.at, Policy.MARTIAL_LAW, true)));
        assertEquals("", strict.no(new HoldingCommand.Appoint(strict.at, Optional.of(new Governor("isolde", "Isolde", new Skills(16, 8, 7, 7))))));
        calm.sim.advance(30L * CampaignDate.HOURS_PER_DAY);
        strict.sim.advance(30L * CampaignDate.HOURS_PER_DAY);
        assertEquals(0, calm.place().garrison());
        assertTrue(strict.place().garrison() > 5, "conscripts: " + strict.place().garrison());
        assertTrue(strict.sim.stewardship().boons(strict.sim.state(), strict.at).get(Boon.SECURITY) > 20);
        strict.sound();
        assertEquals("", strict.no(new HoldingCommand.Appoint(strict.at, Optional.empty())));
        assertTrue(strict.estate().governor().isEmpty());
    }

    /** Years of ruling a castle and a town: the books always balance, things come up and are settled, and nobody goes broke for good. */
    @Test
    void castlesAndTownsCanBeHeldForYears() {
        for (SettlementType type : List.of(SettlementType.CASTLE, SettlementType.TOWN)) {
            Seat s = Seat.take(2, type, 300_000);
            assertEquals("", s.no(new HoldingCommand.Appoint(s.at, Optional.of(new Governor("isolde", "Isolde", new Skills(14, 9, 8, 7))))));
            assertEquals("", s.no(new HoldingCommand.Order(s.at, Policy.FESTIVALS, true)));
            int settled = 0;
            int seen = 0;
            for (int day = 0; day < 2 * CampaignDate.DAYS_PER_YEAR; day++) {
                s.sim.advance(CampaignDate.HOURS_PER_DAY);
                s.sound();
                List<Tidings> l = s.estate().tidings();
                int fresh = Math.min(l.size(), s.estate().told() - seen);
                settled += (int) l.subList(l.size() - fresh, l.size()).stream().filter(t -> t.kind() == Tidings.Kind.SETTLED).count();
                seen = s.estate().told();
                if (day % 5 == 0 && s.estate().matter().isPresent()) {
                    assertEquals("", s.no(new HoldingCommand.Decide(s.at, s.sim.stewardship().rules().matters().get(s.estate().matter().get().kind()).choices().size() - 1)));
                }
            }
            assertTrue(settled > 20, type + " had " + settled + " matters");
            assertTrue(s.place().population() > 60 && s.place().loyalty() > 25, type + ": " + s.place().population() + " people, loyalty " + s.place().loyalty());
            assertTrue(s.chest() > 0, type + " chest " + s.chest());
        }
    }

    @Test
    void savingAnEstateDoesNotChangeItsFuture() throws Exception {
        Seat s = Seat.take(1, SettlementType.VILLAGE, 200_000);
        assertEquals("", s.no(new HoldingCommand.Raise(s.at, "smithy", "village/smithy", SITE, 2, 2)));
        assertEquals("", s.no(new HoldingCommand.Order(s.at, Policy.FESTIVALS, true)));
        assertEquals("", s.no(new HoldingCommand.Appoint(s.at, Optional.of(new Governor("isolde", "Isolde", new Skills(14, 9, 8, 7))))));
        s.sim.advance(12L * CampaignDate.HOURS_PER_DAY + 5);
        CampaignSaves saves = new CampaignSaves(new CampaignStore(dir), Worlds.CONTENT, "test");
        saves.write(saves.snapshot(s.sim));
        Simulation again = saves.load(new SimpleEventBus());
        assertEquals(s.sim.state().estates(), again.state().estates());
        s.sim.advance(40L * CampaignDate.HOURS_PER_DAY);
        again.advance(40L * CampaignDate.HOURS_PER_DAY);
        assertEquals(saves.fingerprint(saves.snapshot(s.sim)), saves.fingerprint(saves.snapshot(again)));
    }

    @Test
    void aLostHoldingIsNoLongerRun() {
        Seat s = Seat.take(1, SettlementType.VILLAGE, 200_000);
        s.no(new HoldingCommand.Register(s.at, "well", SITE));
        s.no(new HoldingCommand.Order(s.at, Policy.FESTIVALS, true));
        Kingdom other = s.sim.state().standingKingdoms().stream().filter(k -> !k.id().equals(s.house.kingdom())).findFirst().orElseThrow();
        assertTrue(s.sim.apply(new StrategicCommand.ChangeFealty(s.house.id(), other.id())).accepted());
        s.sim.advance(CampaignDate.HOURS_PER_DAY);
        assertTrue(s.estate().policies().isEmpty());
        assertTrue(s.estate().has("well"), "what was built stays");
        assertEquals("owner", s.no(new HoldingCommand.Order(s.at, Policy.FESTIVALS, true)));
    }

    /** Skill helps, but nothing is certain, and everything adds up. */
    @Test
    void oddsAddUpAndFavourTheSkilled() {
        Seat s = Seat.take(1, SettlementType.VILLAGE, 0);
        s.sim.advance(CampaignDate.HOURS_PER_DAY);
        Stewardship w = s.sim.stewardship();
        for (MatterKind k : w.rules().matters().values()) {
            for (MatterKind.Choice c : k.choices()) {
                List<Double> plain = w.odds(s.sim.state(), s.estate(), c);
                Estate led = s.estate().withGovernor(Optional.of(new Governor("x", "X", new Skills(18, 18, 18, 18))));
                List<Double> skilled = w.odds(s.sim.state(), led, c);
                assertEquals(1, plain.stream().mapToDouble(d -> d).sum(), 1e-9);
                for (int i = 0; i < plain.size(); i++) {
                    if (c.outcomes().get(i).good()) {
                        assertTrue(skilled.get(i) >= plain.get(i), k.id() + "/" + c.id());
                    }
                }
            }
            k.when().forEach(d -> d.met(x -> w.value(s.sim.state(), s.place(), x)));
        }
    }

    @Test
    void aCastleFeedsItsLordAndItsGarrison() {
        for (long seed : new long[] {7, 42}) {
            Seat x = Seat.take(seed, SettlementType.CASTLE, 30_000);
            int soldiers = x.sim.state().settlements().get(x.at).garrison();
            x.sim.advance(24 * 30);
            assertTrue(x.sim.state().clans().get(x.house.id()).treasury() > 60_000, "the crown pays for a castle that is held for it");
            assertTrue(x.sim.state().settlements().get(x.at).garrison() > soldiers, "and its walls are manned");
        }
    }
}
