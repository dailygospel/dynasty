package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.rpg.story.Check;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.story.Facts;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.rpg.story.QuestLog;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StoryTest {
    private static final RpgContent RULES = SheetTest.RULES;
    /** Things that happen in the world rather than in a conversation. */
    private static final Set<String> WORLD = Set.of("take:journal", "open:vault", "slay:prelate");

    @Test
    void checksReadAsWritten() {
        Facts f = s -> Map.of("flag:a", 1.0, "coin", 500.0, "quest:bell", 2.0).getOrDefault(s, 0.0);
        assertTrue(Check.parse("flag:a").holds(f));
        assertFalse(Check.parse("!flag:a").holds(f));
        assertTrue(Check.parse("!flag:b").holds(f));
        assertTrue(Check.parse("coin >= 500").holds(f));
        assertFalse(Check.parse("coin > 500").holds(f));
        assertTrue(Check.parse("quest:bell = 2").holds(f));
        assertTrue(Check.parse("coin<501").holds(f));
        assertThrows(IllegalArgumentException.class, () -> Check.parse("coin is plenty"));
        assertThrows(IllegalArgumentException.class, () -> Deed.parse("explode now"));
        assertThrows(IllegalArgumentException.class, () -> Deed.parse("give bread"));
        assertEquals("presence", Check.parse("presence >= 5").talent());
    }

    @Test
    void aQuestWaitsForAllItsGoals() {
        QuestLog log = new QuestLog();
        Quest bell = RULES.quests().get("bell");
        assertEquals(1, log.start(bell).size());
        assertEquals(List.of(), log.start(bell), "a story begins once");
        assertEquals(List.of(), log.hear(RULES.quests(), "slay:prelate", 1), "too early to count");
        for (String e : List.of("take:journal", "tell:maud", "tell:corvane", "take:seal", "open:vault")) {
            List<QuestLog.Change> c = log.hear(RULES.quests(), e, 1);
            assertEquals(QuestLog.Change.Kind.STAGE, c.get(c.size() - 1).kind(), e);
        }
        assertEquals(6, log.value(RULES.quests(), "quest", "bell"));
        assertEquals(1, log.hear(RULES.quests(), "slay:prelate", 1).size(), "Odo is still down there");
        assertEquals(6, log.value(RULES.quests(), "quest", "bell"));
        assertEquals(2, log.hear(RULES.quests(), "find:odo", 1).size());
        log.hear(RULES.quests(), "choose:shard", 1);
        List<QuestLog.Change> end = log.hear(RULES.quests(), "end:maud", 1);
        assertEquals(QuestLog.Change.Kind.FINISHED, end.get(1).kind());
        assertEquals(bell.reward(), end.get(1).deeds());
        assertEquals(1, log.value(RULES.quests(), "done", "bell"));
        assertEquals("", log.followed());
    }

    /** Whatever can count towards a goal happens in the world or is said by somebody. */
    @Test
    void everyGoalCanBeReached() {
        Set<String> said = new HashSet<>(WORLD);
        for (Dialogue d : RULES.dialogues().values()) {
            for (Dialogue.Node n : d.nodes().values()) {
                List<Deed> deeds = new ArrayList<>(n.deeds());
                n.choices().forEach(c -> deeds.addAll(c.deeds()));
                deeds.stream().filter(x -> x.verb().equals("event")).forEach(x -> said.add(x.args().get(0)));
            }
        }
        for (Quest q : RULES.quests().values()) {
            q.stages().forEach(s -> s.goals().forEach(g -> assertTrue(said.contains(g.event()), q.id() + " waits for " + g.event())));
        }
    }

    /** Nobody is stuck in a conversation, and every line can come up. */
    @Test
    void conversationsHaveNoDeadEndsOrLostLines() {
        for (Dialogue d : RULES.dialogues().values()) {
            Set<String> seen = new HashSet<>();
            ArrayDeque<String> open = new ArrayDeque<>();
            d.greetings().forEach(g -> open.add(g.to()));
            while (!open.isEmpty()) {
                String at = open.poll();
                if (!at.equals(Dialogue.END) && seen.add(at)) {
                    d.nodes().get(at).choices().forEach(c -> open.add(c.to()));
                }
            }
            assertEquals(d.nodes().keySet(), seen, d.id() + " has lines nobody will hear");
            for (String from : seen) {
                assertTrue(reachesEnd(d, from), d.id() + "/" + from + " never ends");
            }
            // A stranger without skills can always answer something.
            Dialogue.Node first = d.open(s -> 0);
            assertTrue(Dialogue.offered(first, s -> 0).stream().anyMatch(i -> Dialogue.all(first.choices().get(i).needs(), s -> 0)), d.id());
        }
    }

    private static boolean reachesEnd(Dialogue d, String from) {
        Set<String> seen = new HashSet<>();
        ArrayDeque<String> open = new ArrayDeque<>(List.of(from));
        while (!open.isEmpty()) {
            String at = open.poll();
            if (at.equals(Dialogue.END)) {
                return true;
            }
            if (seen.add(at)) {
                d.nodes().get(at).choices().forEach(c -> open.add(c.to()));
            }
        }
        return false;
    }

    @Test
    void theRookCanBePaidPersuadedOrFought() {
        Dialogue.Node have = RULES.dialogues().get("rook").nodes().get("have");
        Facts rich = s -> s.equals("coin") ? 2000 : 0;
        Facts charming = s -> s.equals("presence") ? 6 : 0;
        assertEquals(4, Dialogue.offered(have, s -> 0).size(), "every way is shown, even the closed ones");
        assertEquals(1, have.choices().stream().filter(c -> Dialogue.all(c.needs(), s -> 0)).count());
        assertEquals(2, have.choices().stream().filter(c -> Dialogue.all(c.needs(), rich)).count());
        assertEquals(2, have.choices().stream().filter(c -> Dialogue.all(c.needs(), charming)).count());
        assertNotEquals("seal", RULES.dialogues().get("rook").open(s -> 0).id());
    }

    /** Money that is owed comes before small talk, however far the stories have got. */
    @Test
    void whoeverOwesPayPaysFirst() {
        int payers = 0;
        for (Dialogue d : RULES.dialogues().values()) {
            if (d.nodes().values().stream().noneMatch(n -> n.deeds().stream().anyMatch(x -> x.verb().equals("collect")))) {
                continue;
            }
            payers++;
            for (int stage = 0; stage < 8; stage++) {
                int at = stage;
                // Everything else that could be true is true: old friends, finished stories.
                Facts f = s -> s.startsWith("quest:") ? at : 1;
                Dialogue.Way first = d.greetings().stream().filter(w -> w.when().stream().allMatch(c -> c.holds(f))).findFirst().orElseThrow();
                assertTrue(d.nodes().get(first.to()).deeds().stream().anyMatch(x -> x.verb().equals("collect")), d.id() + " forgets the pay at stage " + stage);
            }
        }
        assertEquals(4, payers);
    }
}
