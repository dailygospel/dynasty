package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.chronicle.Progress;
import dev.dynasty.rpg.chronicle.Progress.Matter;
import dev.dynasty.rpg.chronicle.Stash;
import dev.dynasty.rpg.chronicle.Stash.Thing;
import dev.dynasty.rpg.standing.Rank;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ChronicleTest {
    private static final RpgContent RULES = SheetTest.RULES;

    private static Thing thing(String id, int count) {
        return new Thing(id, 0, "", count);
    }

    private static Stash at(int x, Thing... things) {
        return new Stash(x, 64, 0, "Lyonville", true, List.of(things));
    }

    private static Map<Matter, Progress> progress(Saga s) {
        return Progress.all(s, RULES, 40).stream().collect(Collectors.toMap(Progress::of, Function.identity()));
    }

    @Test
    void whatOnePutsIntoASharedChestIsTheirsAndNothingElse() {
        List<Thing> theirs = List.of(thing("bread", 4), thing("coal", 9));
        assertEquals(List.of(), Stash.settle(List.of(), theirs, theirs), "looking is not owning");
        List<Thing> with = List.of(thing("bread", 4), thing("coal", 9), thing("bread", 6));
        List<Thing> mine = Stash.settle(List.of(), theirs, with);
        assertEquals(List.of(thing("bread", 6)), mine);
        assertEquals(List.of(thing("bread", 1)), Stash.settle(mine, with, List.of(thing("bread", 5), thing("coal", 9))), "one takes one's own first");
        assertEquals(List.of(), Stash.settle(mine, with, List.of(thing("coal", 2))), "and never owes any");
        assertEquals(List.of(thing("bread", 2)), Stash.settle(mine, List.of(thing("bread", 2)), List.of(thing("bread", 2))), "nor owns more than is left");
    }

    @Test
    void aFineSwordIsNotAPlainOne() {
        List<Thing> both = List.of(new Thing("sword", 1, "", 1), new Thing("sword", 0, "", 1), new Thing("sword", 1, "", 1));
        assertEquals(List.of(new Thing("sword", 1, "", 2), new Thing("sword", 0, "", 1)), Stash.sorted(both));
    }

    @Test
    void theCompassPointsOnlyToWhatIsStillThere() {
        Chronicle c = new Chronicle();
        c.keep(at(1, thing("bread", 1)));
        c.keep(at(2, thing("coal", 1)));
        assertEquals(2, c.stashes().getFirst().x(), "the latest comes first");
        c.seek("7,7,7");
        assertTrue(c.sought().isEmpty());
        c.seek(at(1).key());
        assertEquals(1, c.sought().orElseThrow().x());
        c.seek(at(1).key());
        assertTrue(c.sought().isEmpty(), "asking twice takes it back");
        c.seek(at(1).key());
        c.keep(at(1));
        assertTrue(c.sought().isEmpty(), "an empty chest is not worth looking for");
        assertEquals(1, c.stashes().size());
        c.keep(at(1, thing("bread", 1)));
        assertTrue(c.sought().isEmpty(), "nor does it come back by itself");
        for (int i = 0; i < Chronicle.MOST + 5; i++) {
            c.keep(at(100 + i, thing("bread", 1)));
        }
        assertEquals(Chronicle.MOST, c.stashes().size());
        assertTrue(c.stash(at(2).key()).isEmpty(), "the oldest goes first");
    }

    @Test
    void progressStartsAtNothingAndCanBeCompleted() {
        Saga s = new Saga();
        s.begin(SheetTest.squire());
        Map<Matter, Progress> p = progress(s);
        assertEquals(0, p.get(Matter.STORY).have());
        assertEquals(0, p.get(Matter.PLACES).have());
        assertEquals(Rank.SELLSWORD.renown(), p.get(Matter.RANK).most());

        s.quests().start(RULES.quests().get(Progress.STORY));
        s.quests().hear(RULES.quests(), "take:journal", 1);
        assertEquals(1, progress(s).get(Matter.STORY).have());
        assertTrue(s.chronicle().visit(Chronicle.settlement(3)));
        assertFalse(s.chronicle().visit(Chronicle.settlement(3)), "a place is found once");
        assertEquals(1, progress(s).get(Matter.PLACES).have());

        RULES.quests().values().forEach(q -> {
            s.quests().start(q);
            s.quests().finish(q, true);
        });
        p = progress(s);
        assertTrue(p.get(Matter.STORY).isDone());
        assertTrue(p.get(Matter.SIDES).isDone());
        s.sheet().orElseThrow().renown(Rank.SELLSWORD.renown());
        assertEquals(Rank.VASSAL.renown(), progress(s).get(Matter.RANK).most());
        progress(s).values().forEach(x -> assertTrue(x.share() >= 0 && x.share() <= 1, x.toString()));
    }

    @Test
    void deedsAndPlacesAreSaved() {
        Saga s = new Saga();
        s.begin(SheetTest.squire());
        s.chronicle().did(Chronicle.Feat.FOES);
        s.chronicle().did(Chronicle.Feat.FOES);
        s.chronicle().visit("vault");
        s.chronicle().keep(at(5, new Thing("dynasty:falchion", 2, "dynasty.storied.meridian", 1)));
        s.chronicle().seek(at(5).key());
        Saga again = Sagas.single(Sagas.single(s));
        assertEquals(2, again.chronicle().times(Chronicle.Feat.FOES));
        assertTrue(again.chronicle().knows("vault"));
        assertEquals(s.chronicle().stashes(), again.chronicle().stashes());
        assertTrue(again.chronicle().sought().isPresent());
    }
}
