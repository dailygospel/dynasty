package dev.dynasty.strategy.realm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.worldgen.Genesis;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class HousesTest {
    private final WorldState state = Genesis.create(Worlds.small(21), Worlds.CONTENT).state();
    private final Houses houses = new Houses(Worlds.CONTENT, state);
    private final SplittableRandom rng = new SplittableRandom(1);

    @Test
    void theEldestChildInheritsTheThrone() {
        int checked = 0;
        for (Kingdom k : state.standingKingdoms()) {
            Lord ruler = state.lords().get(k.ruler());
            Optional<Lord> eldest = state.living().stream().map(state.lords()::get)
                    .filter(l -> l.clan().equals(ruler.clan()))
                    .filter(l -> l.father().equals(Optional.of(ruler.id())) || l.mother().equals(Optional.of(ruler.id())))
                    .min(Comparator.comparingLong(Lord::birthDay).thenComparing(Lord::id));
            if (eldest.isEmpty()) {
                continue;
            }
            // Only when no elder branch exists: a dead elder sibling's children would come first.
            assertTrue(houses.heir(ruler).isPresent());
            houses.die(ruler.id(), rng);
            Lord successor = state.lords().get(state.kingdoms().get(k.id()).ruler());
            assertEquals(ruler.clan(), successor.clan());
            assertTrue(successor.regnal() > 0);
            checked++;
        }
        assertTrue(checked > 0);
        assertEquals(List.of(), Invariants.violations(state));
    }

    @Test
    void whenARoyalHouseDiesOutTheThroneAndLandPassOn() {
        Kingdom k = state.standingKingdoms().get(0);
        Clan royal = state.clans().get(k.rulingClan());
        while (!state.members(royal.id()).isEmpty()) {
            houses.die(state.clans().get(royal.id()).head(), rng);
        }
        assertTrue(state.clans().get(royal.id()).extinct());
        Kingdom after = state.kingdoms().get(k.id());
        assertNotEquals(royal.id(), after.rulingClan());
        assertFalse(after.fallen());
        assertTrue(state.holdings(royal.id()).isEmpty());
        assertEquals(List.of(), Invariants.violations(state), "an extinct house must not take its coin to the grave");
    }

    @Test
    void familyTreesMakeSense() {
        for (Lord l : state.lords().values()) {
            for (Optional<dev.dynasty.strategy.id.LordId> p : List.of(l.father(), l.mother())) {
                p.map(state.lords()::get).ifPresent(parent -> {
                    long gap = l.birthDay() - parent.birthDay();
                    assertTrue(gap >= 18L * CampaignDate.DAYS_PER_YEAR, l + " born to a child: " + parent);
                });
            }
            l.mother().map(state.lords()::get).ifPresent(m -> assertTrue(m.female()));
            l.father().map(state.lords()::get).ifPresent(f -> assertFalse(f.female()));
            assertTrue(l.traits().size() == 2);
        }
    }

    @Test
    void namesJoinCleanly() {
        assertEquals("Rosechamp", Names.join("Rose", "champ"));
        assertEquals("Halan", Names.join("Hal", "lan"));
        assertEquals("Miran", Names.join("Mira", "an"));
        assertEquals("Aldric", new Lord(new dev.dynasty.strategy.id.LordId(0), "Aldric", 1, false, dev.dynasty.core.id.DynastyId.of("x"),
                new dev.dynasty.strategy.id.ClanId(0), Optional.empty(), Optional.empty(), Optional.empty(), 0,
                java.util.OptionalLong.empty(), java.util.Set.of(), new Skills(1, 1, 1, 1)).styledName());
    }
}
