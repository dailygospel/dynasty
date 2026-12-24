package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.mounted.Breed;
import dev.dynasty.combat.mounted.Points;
import dev.dynasty.combat.mounted.Steed;
import dev.dynasty.rpg.company.Mount;
import dev.dynasty.rpg.work.Stalls;
import dev.dynasty.rpg.work.Ware;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class StallsTest {
    private static final RpgContent RULES = RpgContent.loadBundled();
    private static final Map<String, Steed> STEEDS = CombatContent.loadBundled().steeds();
    private static final List<Ware> KINDS = RULES.shops().get("stable").stream().filter(w -> !w.horse().isEmpty()).toList();
    private static final int COATS = 8;

    private static List<Stalls.Offer> inn(long seed) {
        return Stalls.offers(new SplittableRandom(seed), KINDS, RULES.horses(), COATS);
    }

    @Test
    void everyInnHasAChoice() {
        Set<Integer> many = new HashSet<>();
        Set<String> kinds = new HashSet<>();
        for (long seed = 0; seed < 2000; seed++) {
            List<Stalls.Offer> all = inn(seed);
            many.add(all.size());
            all.forEach(o -> kinds.add(o.horse().kind()));
            assertEquals(all.size(), all.stream().map(o -> o.horse().name()).distinct().count(), "two of a name");
            assertEquals(all.size(), all.stream().map(o -> o.horse().coat()).distinct().count(), "two of a coat");
            assertTrue(all.stream().map(o -> o.horse().kind()).distinct().count() > 1, "only one kind");
            assertEquals(all.stream().sorted(Comparator.comparingLong(Stalls.Offer::price)).toList(), all);
            // The hint to buy a horse comes with this much coin.
            assertTrue(all.getFirst().price() <= 3200, "nothing to be had for a beginner");
            assertEquals(all, inn(seed), "other horses at a second look");
        }
        assertEquals(Set.of(3, 4, 5), many);
        assertEquals(Set.of("rouncey", "courser", "destrier"), kinds);
    }

    @Test
    void thePointsTellHorsesApart() {
        Set<Points.Purpose> seen = EnumSet.noneOf(Points.Purpose.class);
        for (long seed = 0; seed < 2000; seed++) {
            for (Stalls.Offer o : inn(seed)) {
                Points p = Points.of(o.horse().breed().of(STEEDS.get(o.horse().kind())));
                seen.add(p.purpose());
                for (int v : new int[] {p.speed(), p.start(), p.health(), p.charge()}) {
                    assertTrue(v > 1 && v <= 100, p.toString());
                }
                if (o.horse().kind().equals("destrier")) {
                    assertTrue(p.purpose() == Points.Purpose.CHARGE || p.purpose() == Points.Purpose.FRONT || p.health() + p.charge() > 95, p.toString());
                }
            }
        }
        assertEquals(EnumSet.allOf(Points.Purpose.class), seen);
        Points first = Points.of(STEEDS.get(Mount.FIRST));
        KINDS.forEach(w -> assertTrue(Points.of(STEEDS.get(w.horse())).speed() > first.speed()));
    }

    @Test
    void aBetterHorseCostsMoreAndIsBetter() {
        Steed courser = STEEDS.get("courser");
        Breed best = new Breed(Breed.FLEET, Breed.FAR, Breed.FAR, Breed.FAR);
        assertTrue(best.of(courser).speed() > courser.speed() && best.of(courser).health() > courser.health());
        Mount plain = new Mount("courser", 1, "Bramble");
        assertEquals(6800, Stalls.worth(plain, KINDS));
        assertTrue(Stalls.worth(new Mount("courser", 1, 0, "Bramble", best), KINDS) > 6800);
        assertEquals(0, Stalls.worth(new Mount(Mount.FIRST, 1, "Bramble"), KINDS));
        for (Breed b : List.of(best, best.opposite(), Breed.PLAIN, new Breed(-3, 7, -11, 2))) {
            assertEquals(b, Breed.unpacked(b.packed()));
        }
    }

    @Test
    void horsesKeepTheirNamesAndOldOnesGoOn() {
        Saga s = Sagas.single(com.google.gson.JsonParser.parseString("{\"horse\":{\"kind\":\"courser\",\"coat\":3,\"lame\":0}}"));
        assertEquals(new Mount("courser", 3, ""), s.horse().orElseThrow());
        Mount m = new Mount("courser", 3, 0, "Bramble", new Breed(-3, 7, -11, 2));
        s.horse(m.struck(5));
        Mount back = Sagas.single(Sagas.single(s)).horse().orElseThrow();
        assertTrue(back.is(m) && !back.isSound(6));
        assertFalse(back.is(new Mount("courser", 3, "Bramble")));
        // Nothing that was paid for is lost when another horse is tamed; only the packhorse goes its way.
        s = new Saga();
        s.horse(new Mount(Mount.FIRST, 0, "Acorn"));
        s.ride(m);
        assertTrue(s.stabled().isEmpty());
        s.ride(new Mount("rouncey", 2, "Briar"));
        assertEquals(List.of(m), Sagas.single(Sagas.single(s)).stabled());
    }
}
