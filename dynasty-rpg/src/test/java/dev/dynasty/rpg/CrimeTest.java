package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.dynasty.rpg.crime.Loot;
import dev.dynasty.rpg.crime.Rap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CrimeTest {
    private static final Loot LOOT = SheetTest.RULES.loot();

    @Test
    void everyStashHoldsWhatItPromises() {
        SplittableRandom dice = new SplittableRandom(4);
        LOOT.stashes().forEach((name, s) -> {
            Set<String> seen = new TreeSet<>();
            for (int i = 0; i < 4000; i++) {
                Map<String, Integer> got = s.roll(dice);
                assertTrue(got.size() >= s.least() && got.size() <= s.most(), name + " held " + got);
                for (Loot.Find f : s.finds()) {
                    int n = got.getOrDefault(f.item(), f.least());
                    assertTrue(n >= f.least() && n <= f.most(), name + " held " + n + " of " + f.item());
                }
                seen.addAll(got.keySet());
            }
            assertEquals(s.finds().size(), seen.size(), name + " never holds some of its things");
        });
    }

    /** A cottage is worth a look, a lord's chest is worth a risk, and neither replaces honest work. */
    @Test
    void richerPlacesHoldMore() {
        double house = mean("housing");
        double lord = mean("keep");
        assertTrue(house > 15 && house < 120, "a cottage barrel holds " + house);
        assertTrue(lord > 5 * house && lord < 1200, "a lord's chest holds " + lord);
        assertTrue(mean("no such building") > 0);
    }

    private static double mean(String function) {
        SplittableRandom dice = new SplittableRandom(9);
        Loot.Stash s = LOOT.stashes().get(LOOT.kind(function));
        return java.util.stream.IntStream.range(0, 4000).mapToLong(i -> LOOT.worth(s.roll(dice))).average().orElseThrow();
    }

    @Test
    void lootThatCannotBeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Loot.Find("x", 1, 3, 2));
        assertThrows(IllegalArgumentException.class, () -> new Loot.Stash(1, 2, List.of(new Loot.Find("x", 1, 1, 1))));
        assertThrows(IllegalArgumentException.class, () -> new Loot(LOOT.stashes(), LOOT.kinds(), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new Loot(LOOT.stashes(), Map.of("inn", "nowhere"), LOOT.worth()));
    }

    @Test
    void aPlaceRemembersAThiefForAWhile() {
        Rap r = new Rap();
        r.steal(3, Map.of("bread", 2), 30, 10);
        assertEquals(Rap.FEE + 60, r.fine(3, 10));
        assertEquals(0, r.fine(4, 10), "other places know nothing of it");
        r.steal(3, Map.of("bread", 1), 15, 12);
        assertEquals(Rap.FEE + 90, r.fine(3, 12), "the fee is due once");
        assertEquals(Rap.FEE + 90, r.fine(3, 12 + Rap.MEMORY - 1));
        assertEquals(Map.of("bread", 3), r.restore(3));
        assertTrue(r.restore(3).isEmpty(), "nothing is taken back twice");
        assertEquals(Rap.FEE + 90, r.fine(3, 12));
        assertEquals(0, r.fine(3, 12 + Rap.MEMORY));
    }

    /** Even with a little luck, sleeping where one should not costs more than a bed at the inn. */
    @Test
    void anHonestBedIsTheCheaperOne() {
        var ask = SheetTest.RULES.dialogues().get("innkeeper").nodes().get("hello").choices().stream()
                .filter(c -> c.deeds().stream().anyMatch(d -> d.verb().equals("room"))).findFirst().orElseThrow();
        long price = -ask.deeds().stream().filter(d -> d.verb().equals("coin")).findFirst().orElseThrow().number(0);
        assertTrue(price > 0 && Rap.TRESPASS * 2 / 3 > price, "a bed costs " + price);
        assertEquals(1, Rap.nights(Rap.TRESPASS));
    }

    @Test
    void worseDeedsMeanLongerNights() {
        assertEquals(1, Rap.nights(Rap.FEE));
        assertEquals(1, Rap.nights(1000));
        assertEquals(2, Rap.nights(1001));
        assertEquals(3, Rap.nights(Rap.BLOOD + Rap.RESISTING + 1));
        assertEquals(3, Rap.nights(1_000_000));
    }

    @Test
    void aCellOutlastsSavingAndOldSavesKnowNoCrime() {
        Saga s = new Saga();
        s.rap().steal(5, Map.of("cup", 1), 200, 2);
        s.rap().lock(5, 8);
        Saga back = Sagas.single(Sagas.single(s));
        assertTrue(back.rap().isLocked());
        assertEquals(8, back.rap().cell());
        assertEquals(5, back.rap().by());
        assertEquals(Rap.FEE + 400, back.rap().fine(5, 2 + Rap.MEMORY), "whoever sits in a cell is not forgotten");
        back.rap().unlock();
        back.rap().clear(5);
        assertFalse(back.rap().isLocked());
        assertEquals(0, back.rap().fine(5, 2));
        Saga old = Sagas.single(JsonParser.parseString("{\"flags\":[\"met_maud\"]}"));
        assertFalse(old.rap().isLocked());
        assertEquals(0, old.rap().fine(5, 2));
    }
}
