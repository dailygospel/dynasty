package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.Gear;
import dev.dynasty.combat.Grade;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.work.Depth;
import dev.dynasty.rpg.work.Smithing;
import dev.dynasty.rpg.work.Ware;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SmithingTest {
    private static final RpgContent RULES = RpgContent.loadBundled();
    private static final Smithing SMITH = RULES.smithing();

    @Test
    void everyGradeCostsMoreThanTheLastAndAsksForMore() {
        for (String item : SMITH.pieces().keySet()) {
            long price = 0;
            Rank rank = Rank.WANDERER;
            for (Grade g : Grade.values()) {
                Optional<Smithing.Work> work = SMITH.work(item, g);
                assertEquals(g.compareTo(Grade.MASTERWORK) >= 0, work.isEmpty(), item);
                if (work.isPresent()) {
                    assertTrue(work.get().price() > price, item + " " + g);
                    assertTrue(work.get().rank().compareTo(rank) >= 0, item + " " + g);
                    price = work.get().price();
                    rank = work.get().rank();
                }
            }
        }
        assertTrue(SMITH.work("minecraft:bread", Grade.PLAIN).isEmpty());
    }

    @Test
    void theSmithSaysWhatIsMissing() {
        Smithing.Work w = SMITH.work("dynasty:mail_armour", Grade.FINE).orElseThrow();
        assertEquals("rank", w.refusal(Rank.WANDERER, 99, Long.MAX_VALUE));
        assertEquals("metal", w.refusal(Rank.SELLSWORD, w.count() - 1, Long.MAX_VALUE));
        assertEquals("coin", w.refusal(Rank.SELLSWORD, w.count(), w.price() - 1));
        assertEquals("", w.refusal(Rank.VASSAL, w.count(), w.price()));
    }

    @Test
    void whatIsSoldAsGearCanBeBetteredAndCostsWhatItIsWorth() {
        for (String shop : List.of("arms", "armour")) {
            for (Ware w : RULES.shops().get(shop)) {
                Smithing.Piece p = SMITH.pieces().get(w.item());
                if (p != null) {
                    assertEquals(p.worth(), w.price(), w.item());
                }
            }
        }
        Set<String> sold = RULES.shops().get("armour").stream().map(Ware::item).collect(Collectors.toSet());
        for (String kind : Gear.KINDS) {
            assertTrue(sold.contains("dynasty:" + kind + "_armour") && sold.contains("dynasty:" + kind + "_helmet"), kind);
        }
        assertTrue(sold.contains(SMITH.steps().get(Grade.FINE).material()), "nobody sells what it takes to begin");
    }

    @Test
    void everyStoriedPieceIsEarnedSomewhere() {
        Set<String> given = RULES.companions().values().stream().map(c -> RULES.quests().get(c.quest()))
                .map(q -> q.reward().stream().filter(d -> d.verb().equals("award")).map(Deed::args).map(List::getFirst).findFirst().orElseThrow(() -> new AssertionError(q.id())))
                .collect(Collectors.toSet());
        assertEquals(RULES.companions().size(), given.size(), "two companions give the same piece");
        given.addAll(Depth.awards(RULES.depths()));
        RULES.quests().values().stream().flatMap(q -> q.reward().stream()).filter(d -> d.verb().equals("award")).forEach(d -> given.add(d.args().getFirst()));
        assertEquals(SMITH.storied().keySet(), given);
    }
}
