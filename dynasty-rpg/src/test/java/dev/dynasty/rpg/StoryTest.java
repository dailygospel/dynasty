package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.story.Audit;
import dev.dynasty.rpg.story.Check;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.story.Facts;
import dev.dynasty.rpg.story.Gamble;
import dev.dynasty.rpg.story.Lead;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.rpg.story.QuestLog;
import dev.dynasty.rpg.story.Scenes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StoryTest {
    private static final RpgContent RULES = SheetTest.RULES;
    private static final Set<String> WORLD = Audit.EVENTS;

    @Test
    void everythingThatWasWrittenCanBeSaid() throws Exception {
        Set<String> written = new HashSet<>();
        try (var files = Files.list(Path.of(RpgContent.class.getResource("/data/dynasty/rpg/dialogue").toURI()))) {
            files.forEach(f -> written.add(f.getFileName().toString().replace(".json", "")));
        }
        assertEquals(written, RULES.dialogues().keySet());
    }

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

    /** A guard at a castle once sent people to an inn that castles do not have. */
    @Test
    void guardsOnlyPraiseAnInnThatIsThere() {
        Dialogue guard = RULES.dialogues().get("guard");
        assertTrue(guard.open(s -> s.equals("night") || s.equals("at:inn") ? 1 : 0).text().contains("The inn's warm"));
        assertTrue(guard.open(s -> s.equals("night") ? 1 : 0).text().contains("no inn"));
        assertEquals("hello", guard.open(s -> s.equals("at:inn") ? 1 : 0).id());
    }

    @Test
    void aQuestWaitsForAllItsGoals() {
        QuestLog log = new QuestLog();
        Quest bell = RULES.quests().get("bell");
        assertEquals(1, log.start(bell).size());
        assertEquals(List.of(), log.start(bell), "a story begins once");
        assertEquals(List.of(), log.hear(RULES.quests(), "slay:prelate", 1), "too early to count");
        for (String e : List.of("take:journal", "tell:maud", "tell:corvane", "take:seal", "tell:whole", "wake:stone_2", "wake:stone_1", "wake:stone_3", "open:vault")) {
            List<QuestLog.Change> c = log.hear(RULES.quests(), e, 1);
            // The stones may be woken in any order, and only the last of them moves the story on.
            boolean waits = e.equals("wake:stone_2") || e.equals("wake:stone_1");
            assertEquals(waits ? QuestLog.Change.Kind.PROGRESS : QuestLog.Change.Kind.STAGE, c.get(c.size() - 1).kind(), e);
        }
        assertEquals(8, log.value(RULES.quests(), "quest", "bell"));
        assertEquals(1, log.hear(RULES.quests(), "slay:prelate", 1).size(), "Odo is still down there");
        assertEquals(8, log.value(RULES.quests(), "quest", "bell"));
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
        said.addAll(RULES.scenes().events());
        for (Dialogue d : RULES.dialogues().values()) {
            for (Dialogue.Node n : d.nodes().values()) {
                Audit.deeds(n).stream().filter(x -> x.verb().equals("event")).forEach(x -> said.add(x.args().get(0)));
            }
        }
        for (Quest q : RULES.quests().values()) {
            q.stages().forEach(s -> s.goals().forEach(g -> assertTrue(said.contains(g.event()), q.id() + " waits for " + g.event())));
        }
    }

    /** Nobody is stuck in a conversation, and every line can come up. */
    @Test
    void conversationsHaveNoDeadEndsOrLostLines() {
        assertEquals(List.of(), Audit.of(RULES).problems());
        for (Dialogue d : RULES.dialogues().values()) {
            // A stranger without skills can always answer something.
            Dialogue.Node first = d.open(s -> 0);
            assertTrue(Dialogue.offered(first, s -> 0).stream().anyMatch(i -> Dialogue.all(first.choices().get(i).needs(), s -> 0)), d.id());
        }
    }

    @Test
    void theRookCanBePaidPersuadedOrFought() {
        Dialogue.Node have = RULES.dialogues().get("rook").nodes().get("have");
        Facts rich = s -> s.equals("coin") ? 4000 : 0;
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
            for (int stage = 0; stage < 10; stage++) {
                int at = stage;
                // Everything else that could be true is true: old friends, finished stories.
                Facts f = s -> s.startsWith("quest:") ? at : 1;
                Dialogue.Way first = d.greetings().stream().filter(w -> w.when().stream().allMatch(c -> c.holds(f))).findFirst().orElseThrow();
                assertTrue(d.nodes().get(first.to()).deeds().stream().anyMatch(x -> x.verb().equals("collect")), d.id() + " forgets the pay at stage " + stage);
            }
        }
        assertEquals(5, payers);
    }

    private static List<String> leads(Map<String, Double> facts) {
        return Lead.open(RULES.leads().values(), s -> facts.getOrDefault(s, 0.0)).stream().map(Lead::id).toList();
    }

    /** Whatever a player has become, the game can always name something to do next. */
    @Test
    void thereIsAlwaysSomethingToDoNext() {
        assertEquals("maud", leads(Map.of("coin", 700.0)).getFirst(), "a new wanderer is sent to Maud");
        for (double coin : new double[] {0, 1500, 50000}) {
            for (double renown : new double[] {0, 50, 1000}) {
                for (String place : List.of("", "hired", "sworn")) {
                    Map<String, Double> f = Map.of("coin", coin, "renown", renown, "horse", 1.0, "men", 4.0, "done:arrival", 1.0, "done:road", 1.0, "done:bell", 1.0,
                            "done:iron", 1.0, place, 1.0);
                    assertFalse(leads(f).isEmpty(), f.toString());
                    assertFalse(leads(f).contains("maud") || leads(f).contains("horse") || leads(f).contains("soldiers"), f.toString());
                    assertEquals(place.isEmpty() && renown >= 50, leads(f).contains("hire"), f.toString());
                }
            }
        }
        assertTrue(leads(Map.of("coin", 3200.0)).containsAll(List.of("horse", "soldiers")));
    }

    /** A nobody carries grain and holds a village long before anybody mentions a vault, and nothing sends them there early. */
    @Test
    void theVaultIsNotWhereAStoryBegins() {
        List<String> order = List.of("arrival", "road", "bell");
        Dialogue maud = RULES.dialogues().get("maud");
        Map<String, Double> f = new java.util.HashMap<>();
        for (String quest : order) {
            Facts facts = s -> f.getOrDefault(s, 0.0);
            Set<String> offered = starts(maud, facts);
            assertEquals(Set.of(quest), offered, "after " + f.keySet());
            assertEquals(quest.equals("arrival") ? "maud" : quest, leads(f).getFirst());
            f.put("quest:" + quest, 1.0);
            assertEquals(Set.of(), starts(maud, facts), "one story at a time");
            f.remove("quest:" + quest);
            f.put("done:" + quest, 1.0);
        }
        assertEquals(List.of(), starts(maud, s -> f.getOrDefault(s, 0.0)).stream().toList());
        // Somebody who was already looking for Odo when these chapters were added goes on doing so.
        assertFalse(leads(Map.of("quest:bell", 7.0)).contains("maud"));
    }

    /** The stories somebody would let a player begin just now. */
    private static Set<String> starts(Dialogue d, Facts facts) {
        Set<String> out = new HashSet<>();
        Set<String> heard = new HashSet<>();
        java.util.ArrayDeque<String> open = new java.util.ArrayDeque<>(List.of(d.open(facts).id()));
        while (!open.isEmpty()) {
            String at = open.poll();
            if (at.equals(Dialogue.END) || !heard.add(at)) {
                continue;
            }
            for (Dialogue.Choice c : d.nodes().get(at).choices()) {
                if (Dialogue.all(c.when(), facts)) {
                    c.deeds().stream().filter(x -> x.verb().equals("start")).forEach(x -> out.add(x.args().get(0)));
                    open.add(c.to());
                }
            }
        }
        return out;
    }

    private static Dialogue.Choice answer(String text, String to) {
        return new Dialogue.Choice(text, List.of(), List.of(), List.of(), to, Optional.empty());
    }

    private static Dialogue.Node node(String id, String text, Dialogue.Choice... choices) {
        return new Dialogue.Node(id, text, List.of(), List.of(choices), "");
    }

    private static List<String> audit(Dialogue d) {
        return new Audit(List.of(d), Set.of("bell"), Set.of("isolde"), List.of(), List.of(), new Scenes(Map.of(), Map.of(), Map.of())).problems();
    }

    /** The audit is only worth something if it notices each kind of mistake. */
    @Test
    void theAuditFindsWhatIsWrong() {
        Dialogue.Way all = new Dialogue.Way(List.of(), "a");
        assertEquals(List.of(), audit(new Dialogue("t", List.of(all), Map.of("a", node("a", "Hello {player}.", answer("Bye.", "end"))))));
        assertProblem("nobody will ever hear", new Dialogue("t", List.of(all), Map.of("a", node("a", "Hi.", answer("Bye.", "end")), "b", node("b", "Lost.", answer("Bye.", "end")))));
        assertProblem("never ends", new Dialogue("t", List.of(all), Map.of("a", node("a", "Hi.", answer("Again.", "a")))));
        assertProblem("nobody knows what", new Dialogue("t", List.of(all), Map.of("a", node("a", "Hi {stranger}.", answer("Bye.", "end")))));
        assertProblem("never gets its turn", new Dialogue("t", List.of(new Dialogue.Way(List.of(Check.parse("night")), "a"),
                new Dialogue.Way(List.of(Check.parse("night"), Check.parse("coin >= 5")), "a"), all), Map.of("a", node("a", "Hi.", answer("Bye.", "end")))));
        for (String odd : List.of("flag:never_set", "quest:unheard_of", "companion:nobody", "trait:tall", "wisdom >= 3", "weather:fine")) {
            assertProblem("can never be so", new Dialogue("t", List.of(new Dialogue.Way(List.of(Check.parse(odd)), "a"), all), Map.of("a", node("a", "Hi.", answer("Bye.", "end")))));
        }
        Dialogue.Choice poor = new Dialogue.Choice("Pay.", List.of(), List.of(Check.parse("coin >= 5")), List.of(), "end", Optional.empty());
        assertProblem("not everybody has an answer", new Dialogue("t", List.of(all), Map.of("a", node("a", "Hi.", poor))));
        assertProblem("without saying why", new Dialogue("t", List.of(all), Map.of("a", node("a", "Hi.", answer("Bye.", "end"),
                new Dialogue.Choice("At night.", List.of(), List.of(Check.parse("night")), List.of(), "end", Optional.empty())))));
        Dialogue.Choice bed = new Dialogue.Choice("A bed.", List.of(), List.of(), List.of(Deed.parse("rest")), "end", Optional.empty());
        assertProblem("nobody can ask for 'rest'", new Dialogue("t", List.of(new Dialogue.Way(List.of(Check.parse("night")), "a"), new Dialogue.Way(List.of(), "b")),
                Map.of("a", node("a", "News!", answer("Bye.", "end")), "b", node("b", "Hi.", bed))));
        assertProblem("do not fit", new Dialogue("t", List.of(all), Map.of("a", node("a", "x".repeat(500), answer("Bye.", "end")))));
        assertThrows(IllegalArgumentException.class, () -> new Dialogue("t", List.of(all), Map.of("a", node("a", "Hi.",
                new Dialogue.Choice("Try.", List.of(), List.of(), List.of(), "end", Optional.of(new Gamble(Gamble.Way.REASON, 5, "nowhere", List.of())))))));
    }

    private static void assertProblem(String what, Dialogue d) {
        assertTrue(audit(d).stream().anyMatch(p -> p.contains(what)), () -> "expected '" + what + "' in " + audit(d));
    }

    @Test
    void theOddsFollowTalentCharacterAndHonour() {
        Gamble flattery = new Gamble(Gamble.Way.FLATTERY, 5, "a", List.of());
        Gamble honesty = new Gamble(Gamble.Way.HONESTY, 5, "a", List.of());
        assertEquals(50, flattery.odds(s -> s.equals("presence") ? 5 : 0));
        assertEquals(66, flattery.odds(s -> s.equals("presence") ? 7 : 0));
        assertEquals(62, flattery.odds(s -> s.equals("presence") ? 5 : s.equals("trait:ambitious") ? 1 : 0));
        assertEquals(40, flattery.odds(s -> s.equals("presence") ? 5 : s.equals("trait:honourable") ? 1 : 0));
        assertEquals(75, honesty.odds(s -> s.equals("will") ? 5 : s.equals("honour") ? 40 : s.equals("trait:honourable") ? 1 : 0));
        assertEquals(Gamble.LEAST, flattery.odds(s -> s.equals("relation") ? -100 : 0));
        assertEquals(Gamble.MOST, flattery.odds(s -> s.equals("presence") ? 10 : 100));
    }

    /** A new player can be hired, serve, swear and hold land with what the game lets them earn, whichever way they go about it. */
    @Test
    void aLordOffersEveryStepFromSwordForHireToVassal() {
        Dialogue lord = RULES.dialogues().get("lord");
        Map<String, Double> f = new java.util.HashMap<>(Map.of("lord:met", 1.0));
        Facts facts = s -> f.getOrDefault(s, 0.0);
        assertTrue(can(lord, "hub_hello", facts, "hire"));
        assertFalse(can(lord, "hire", facts, "signed"), "nobody hires a nobody without being talked into it");
        f.put("renown", 50.0);
        assertTrue(can(lord, "hire", facts, "signed"));
        f.putAll(Map.of("hired", 1.0, "crown:same", 1.0));
        assertTrue(can(lord, "hub_hello", facts, "landless") && !can(lord, "hub_hello", facts, "oath"), "nobody kneels for land that isn't there");
        f.put("crown:land", 1.0);
        assertTrue(can(lord, "hub_hello", facts, "oath") && !can(lord, "hub_hello", facts, "landless"));
        assertTrue(can(lord, "hub_hello", facts, "service") && !can(lord, "hub_hello", facts, "hire"));
        assertFalse(can(lord, "oath", facts, "kneel"));
        f.putAll(Map.of("merit", 20.0, "relation", 10.0));
        assertTrue(can(lord, "oath", facts, "kneel"));
        Dialogue.Choice kneel = lord.nodes().get("kneel").choices().get(0);
        assertEquals(List.of("swear", "fief", "cue", "mood"), kneel.deeds().stream().map(Deed::verb).toList());
        f.putAll(Map.of("hired", 0.0, "sworn", 1.0));
        assertTrue(can(lord, "hub_hello", facts, "favour"));
        f.put("honour", -5.0);
        f.put("sworn", 0.0);
        assertTrue(can(lord, "hub_hello", facts, "untrusted") && !can(lord, "hub_hello", facts, "oath"));
    }

    private static boolean can(Dialogue d, String from, Facts facts, String to) {
        return d.nodes().get(from).choices().stream().anyMatch(c -> c.to().equals(to) && c.gamble().isEmpty() && Dialogue.all(c.when(), facts) && Dialogue.all(c.needs(), facts));
    }

    /** Whoever is trusted without ever having asked can still ask. */
    @Test
    void noCompanionKeepsTheirStoryToThemselves() {
        for (CompanionProfile p : RULES.companions().values()) {
            Dialogue d = RULES.dialogues().get(p.id());
            Map<String, Double> f = Map.of("companion:" + p.id(), 1.0, "approval:" + p.id(), 90.0, "flag:met_" + p.id(), 1.0);
            Set<String> heard = new HashSet<>();
            java.util.ArrayDeque<String> open = new java.util.ArrayDeque<>(List.of(d.open(s -> f.getOrDefault(s, 0.0)).id()));
            Set<String> started = new HashSet<>();
            while (!open.isEmpty()) {
                String at = open.poll();
                if (!at.equals(Dialogue.END) && heard.add(at)) {
                    Audit.deeds(d.nodes().get(at)).stream().filter(x -> x.verb().equals("start")).forEach(x -> started.add(x.args().get(0)));
                    d.nodes().get(at).choices().stream().filter(c -> Dialogue.all(c.when(), s -> f.getOrDefault(s, 0.0))).forEach(c -> open.add(c.to()));
                }
            }
            assertTrue(started.contains(p.quest()), p.id() + " never tells of " + p.quest());
        }
    }

    /** A dozen people with a story each, who agree with nobody about everything. */
    @Test
    void companionsHaveAStoryAndAMindOfTheirOwn() {
        assertEquals(12, RULES.companions().size());
        assertEquals(12, RULES.companions().values().stream().map(CompanionProfile::quest).distinct().count());
        Set<String> deeds = new HashSet<>();
        RULES.dialogues().values().forEach(d -> d.nodes().values().forEach(n -> Audit.deeds(n).stream().filter(x -> x.verb().equals("mood")).forEach(x -> deeds.add(x.args().get(0)))));
        for (CompanionProfile p : RULES.companions().values()) {
            assertTrue(RULES.dialogues().containsKey(p.id()), p.id() + " has nothing to say");
            assertTrue(p.likes().stream().anyMatch(l -> deeds.contains(l.key())) && p.dislikes().stream().anyMatch(l -> deeds.contains(l.key())), p.id());
            assertTrue(Audit.deeds(RULES.dialogues().get(p.id()).nodes().get("part")).isEmpty());
        }
    }
}
