package dev.dynasty.strategy.magic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.holding.Boon;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Fiefs;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.save.CampaignSaves;
import dev.dynasty.strategy.sim.CommandResult;
import dev.dynasty.strategy.sim.CrownCommand;
import dev.dynasty.strategy.sim.HoldingCommand;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Aether, towers and rituals. */
class ArcanaTest {
    private Simulation sim = Worlds.create(Worlds.small(3));
    private final KingdomId old;
    private final ClanId mine;
    private final KingdomId crown;
    private final SettlementId seat;

    ArcanaTest() {
        for (Kingdom k : sim.state().standingKingdoms()) {
            var at = Fiefs.seat(sim.state(), sim.map(), k.id(), SettlementType.TOWN, k.capital(), Set.of()).or(() -> Fiefs.seat(sim.state(), sim.map(), k.id(), SettlementType.CASTLE, k.capital(), Set.of()));
            if (at.isPresent()) {
                old = k.id();
                seat = at.get().id();
                sim.apply(new StrategicCommand.SwearFealty("Aldric", false, "Harrow", DynastyId.parse("dynasty:ostrane"), old));
                mine = sim.state().clans().lastKey();
                assertTrue(sim.apply(new StrategicCommand.GrantFief(seat, mine)).accepted());
                assertTrue(sim.apply(new CrownCommand.Declare(mine, List.of())).accepted());
                crown = sim.state().kingdoms().lastKey();
                return;
            }
        }
        throw new AssertionError("nobody can spare a seat");
    }

    private void tower() {
        CommandResult r = sim.apply(new HoldingCommand.Register(seat, Arcana.TOWER, new Box(0, 60, 0, 8, 85, 8)));
        assertTrue(r.accepted(), r.toString());
    }

    private void days(int n) {
        for (int i = 0; i < n; i++) {
            sim.advance(CampaignDate.HOURS_PER_DAY);
            assertEquals(List.of(), Invariants.violations(sim.state()));
        }
    }

    private double aether() {
        return sim.state().aether().getOrDefault(mine, 0.0);
    }

    private String invoke(String rite, SettlementId at) {
        return sim.apply(new CrownCommand.Invoke(crown, rite, Optional.ofNullable(at))) instanceof CommandResult.Rejected r ? r.reason() : "";
    }

    /** Skips the weeks in which a crown would have to be defended to fill its jars. */
    private void saved(double amount) {
        WorldState s = sim.snapshot();
        s.keepAether(mine, amount);
        // Somebody else pays the masons, or half of what a tower gives would be lost.
        var rich = s.clans().get(s.kingdoms().get(old).rulingClan());
        s.put(rich.withTreasury(rich.treasury() - 1000));
        s.put(s.clans().get(mine).withTreasury(s.clans().get(mine).treasury() + 1000));
        sim = new Simulation(Worlds.CONTENT, sim.map(), s, sim.clock().tick(), new SimpleEventBus());
    }

    @Test
    void aTowerDrawsAetherUntilItsJarsAreFull() {
        double before = sim.arcana().flow(sim.state(), mine);
        assertEquals(40, sim.arcana().room(sim.state(), mine));
        tower();
        saved(10);
        assertTrue(sim.arcana().flow(sim.state(), mine) >= before + 3 - 1e-9);
        assertEquals(100, sim.arcana().room(sim.state(), mine));
        double a = aether();
        days(1);
        assertTrue(aether() > a);
        saved(99);
        days(1);
        assertEquals(100, aether(), 1e-9);
        assertEquals(Set.of(mine), sim.state().aether().keySet(), "somebody nobody plays gathers aether");
    }

    @Test
    void aetherIsGivenAndUsedUpButNeverOwed() {
        assertTrue(sim.apply(new StrategicCommand.ShiftAether(mine, 30)).accepted());
        assertFalse(sim.apply(new StrategicCommand.ShiftAether(mine, -31)).accepted());
        assertFalse(sim.apply(new StrategicCommand.ShiftAether(mine, Double.NaN)).accepted());
        assertTrue(sim.apply(new StrategicCommand.ShiftAether(mine, -10)).accepted());
        assertEquals(20, aether(), 1e-9);
        assertTrue(sim.apply(new StrategicCommand.ShiftAether(mine, 500)).accepted());
        assertEquals(40, aether(), 1e-9);
    }

    @Test
    void aWardKeepsTheLandSafeForAWhile() {
        assertEquals("tower", invoke("ward", null));
        tower();
        assertEquals("aether", invoke("ward", null));
        saved(60);
        double had = aether();
        assertEquals("", invoke("ward", null));
        assertEquals(had - 60, aether(), 1e-9);
        assertEquals("twice", invoke("ward", null));
        assertEquals("busy", invoke("bounty", null));
        assertFalse(sim.arcana().isWarded(sim.state(), seat));
        days(2);
        assertTrue(sim.arcana().isWarded(sim.state(), seat));
        assertTrue(sim.stewardship().boons(sim.state(), seat).get(Boon.SECURITY) >= 14);
        assertTrue(sim.state().chronicle().stream().anyMatch(e -> e.kind() == ChronicleKind.RITUAL_HELD));
        WorldState later = sim.snapshot();
        later.setDay(later.day() + 27);
        sim.arcana().day(later);
        assertTrue(sim.arcana().isWarded(later, seat));
        later.setDay(later.day() + 1);
        sim.arcana().day(later);
        assertFalse(sim.arcana().isWarded(later, seat));
        assertEquals(List.of(), later.rituals());
    }

    @Test
    void aCurseFallsOnOneRegionOfAnEnemyAndNobodyForgetsIt(@TempDir Path dir) throws Exception {
        tower();
        saved(90);
        Settlement field = sim.state().holdings(old).stream().filter(s -> !s.ruined()).findFirst().orElseThrow();
        assertEquals("target", invoke("blight", null));
        assertEquals("target", invoke("blight", seat));
        KingdomId stranger = sim.state().standingKingdoms().stream().map(Kingdom::id).filter(k -> !k.equals(old) && !k.equals(crown)).findFirst().orElseThrow();
        assertEquals("peace", invoke("blight", sim.state().holdings(stranger).getFirst().id()));
        assertEquals("", invoke("blight", field.id()));
        days(3);
        var region = sim.map().site(field.id()).region();
        for (Settlement s : sim.state().settlements().values()) {
            boolean cursed = sim.state().kingdomOf(s).equals(old) && sim.map().site(s.id()).region().equals(region);
            assertEquals(cursed, sim.stewardship().boons(sim.state(), s.id()).get(Boon.HARVEST) < -0.4, s.name());
        }
        assertTrue(sim.state().chronicle().stream().anyMatch(e -> e.kind() == ChronicleKind.LAND_CURSED));

        CampaignSaves saves = new CampaignSaves(new CampaignStore(dir), Worlds.CONTENT, "test");
        saves.write(saves.snapshot(sim));
        Simulation again = saves.load(new SimpleEventBus());
        assertEquals(sim.state().rituals(), again.state().rituals());
        assertEquals(sim.state().aether(), again.state().aether());
    }

    @Test
    void aFallenTowerBreaksTheRitual() {
        tower();
        saved(60);
        assertEquals("", invoke("ward", null));
        int id = sim.state().estates().get(seat).buildings().getFirst().id();
        assertTrue(sim.apply(new HoldingCommand.Inspect(seat, id, false)).accepted());
        days(1);
        assertEquals(List.of(), sim.state().rituals());
        assertTrue(sim.state().chronicle().stream().anyMatch(e -> e.kind() == ChronicleKind.RITUAL_BROKEN));
    }
}
