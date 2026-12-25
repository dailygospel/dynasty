package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.Prowess;
import dev.dynasty.rpg.character.Appearance;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Moment;
import dev.dynasty.rpg.character.Perk;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.magic.Spell;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SheetTest {
    static final RpgContent RULES = RpgContent.loadBundled();

    static Sheet squire() {
        return new Sheet(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)), RULES);
    }

    @Test
    void creationRefusesWhatAClientShouldNotSend() {
        Map<Attribute, Integer> fine = Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3);
        assertTrue(new Creation("Aldric of Harrow", "dynasty:ostrane", "squire", 0, fine).problem(RULES).isEmpty());
        assertEquals("name", new Creation("", "dynasty:ostrane", "squire", 0, fine).problem(RULES).orElseThrow());
        assertEquals("name", new Creation("a\nb", "dynasty:ostrane", "squire", 0, fine).problem(RULES).orElseThrow());
        assertEquals("name", new Creation("x".repeat(25), "dynasty:ostrane", "squire", 0, fine).problem(RULES).orElseThrow());
        assertEquals("background", new Creation("A", "dynasty:ostrane", "emperor", 0, fine).problem(RULES).orElseThrow());
        assertEquals("look", new Creation("A", "dynasty:ostrane", "squire", -1, fine).problem(RULES).orElseThrow());
        assertEquals("attributes", new Creation("A", "dynasty:ostrane", "squire", 0, Map.of(Attribute.WILL, 5)).problem(RULES).orElseThrow());
        assertEquals("attributes", new Creation("A", "dynasty:ostrane", "squire", 0, Map.of(Attribute.WILL, 8, Attribute.MIGHT, -2)).problem(RULES).orElseThrow());
        assertEquals("attributes", new Creation("A", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 6)).problem(RULES).orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> new Sheet(new Creation("A", "dynasty:ostrane", "squire", 0, Map.of()), RULES));
    }

    @Test
    void anAppearanceFitsIntoOneNumber() {
        Appearance a = new Appearance(true, 8, 3, 6, 14, 12, 10, 15);
        assertEquals(a, Appearance.of(a.pack()));
        assertEquals(1, a.pack() & 1);
        assertEquals(new Appearance(false, 0, 0, 0, 0, 0, 0, 0), Appearance.of(0));
        assertTrue(new Appearance(true, 15, 15, 15, 15, 15, 15, 15).pack() < Appearance.COUNT);
        assertThrows(IllegalArgumentException.class, () -> new Appearance(false, 16, 0, 0, 0, 0, 0, 0));
        // Whatever a client sends is somebody.
        assertEquals(Appearance.of(Appearance.COUNT - 1), Appearance.of(-1));
    }

    @Test
    void everyBackgroundMakesASoundCharacter() {
        for (String b : RULES.backgrounds().keySet()) {
            Sheet s = new Sheet(new Creation("Maud", "dynasty:ostrane", b, 1, Map.of(Attribute.ENDURANCE, 2, Attribute.PRESENCE, 2, Attribute.INTELLECT, 2)), RULES);
            assertTrue(s.maxHealth() >= 100 && s.maxMana() > 40 && s.purse() > 0, b);
            assertEquals(1, s.level());
        }
    }

    @Test
    void skillsGrowByUseAndAnHourOfFightingReachesAPerk() {
        Sheet s = squire();
        int uses = 0;
        while (s.get(Skill.ONE_HANDED) < Skill.NODE) {
            s.practise(Skill.ONE_HANDED, 1);
            uses++;
        }
        // About twenty outlaws' worth.
        assertTrue(uses > 25 && uses < 90, "uses " + uses);
        double before = s.get(Skill.ONE_HANDED);
        s.practise(Skill.ONE_HANDED, 1);
        assertTrue(s.get(Skill.ONE_HANDED) > before);
        assertTrue(s.get(Skill.ONE_HANDED) < before + 1);
    }

    @Test
    void learningInOneGoOrInStepsComesToTheSame() {
        Sheet a = squire();
        Sheet b = squire();
        List<Sheet.Growth> grown = a.practise(Skill.ARCHERY, 200);
        for (int i = 0; i < 2000; i++) {
            b.practise(Skill.ARCHERY, 0.1);
        }
        assertEquals(a.get(Skill.ARCHERY), b.get(Skill.ARCHERY), 0.05);
        assertEquals(a.level(), b.level());
        assertEquals((int) a.get(Skill.ARCHERY) - Sheet.UNTRAINED, grown.size());
        assertEquals(a.level(), grown.stream().mapToInt(Sheet.Growth::level).max().orElseThrow());
    }

    @Test
    void levelsNeedMoreAndMore() {
        double step = 0;
        for (int l = 2; l < 60; l++) {
            double next = Sheet.needed(l) - Sheet.needed(l - 1);
            assertTrue(next > step);
            assertEquals(l, Sheet.levelAt(Sheet.needed(l)));
            assertEquals(l - 1, Sheet.levelAt(Sheet.needed(l) - 0.01));
            step = next;
        }
    }

    /** A first evening: a dozen outlaws, two jobs and one story of three steps. */
    @Test
    void aFirstEveningBringsPointsToSpend() {
        Sheet s = squire();
        for (int foe = 0; foe < 12; foe++) {
            s.practise(Skill.ONE_HANDED, 4);
            s.gain(11);
        }
        int fights = s.level();
        s.accomplish(0.35);
        s.accomplish(0.35);
        s.accomplish(0.15);
        s.accomplish(0.15);
        s.accomplish(0.6);
        assertTrue(fights >= 3 && fights <= 5, "level " + fights);
        assertTrue(s.level() >= 5 && s.level() <= 7, "level " + s.level());
        assertEquals(s.level() / Sheet.POINT_EVERY, s.points());
    }

    @Test
    void oldCharactersGetThePointsTheyWouldHaveNow() {
        Sheet s = squire();
        s.gain(Sheet.needed(9));
        assertEquals(4, s.points());
        s.raise(Attribute.WILL);
        s.settle(RULES);
        assertEquals(3, s.points(), "nothing is given twice");
        // Saved when there was a point every four levels: two of them, one of which is spent.
        var tree = new com.google.gson.Gson().toJsonTree(s).getAsJsonObject();
        tree.addProperty("points", 1);
        Sheet old = new com.google.gson.Gson().fromJson(tree, Sheet.class);
        old.settle(RULES);
        assertEquals(3, old.points());
    }

    @Test
    void perksComeOneAtATimeAndChangeTheRules() {
        Sheet s = squire();
        List<Perk> choice = RULES.perks(Skill.ONE_HANDED);
        assertFalse(s.take(choice.get(0)));
        while (s.get(Skill.ONE_HANDED) < Skill.NODE) {
            s.practise(Skill.ONE_HANDED, 5);
        }
        assertTrue(s.take(choice.get(0)));
        assertFalse(s.take(choice.get(0)));
        assertFalse(s.take(choice.get(1)), "the second waits for 50");
        assertEquals(0.6, s.prowess(RULES, Skill.ONE_HANDED).riposte(), 1e-9);
        while (s.get(Skill.ONE_HANDED) < 2 * Skill.NODE) {
            s.practise(Skill.ONE_HANDED, 50);
        }
        assertTrue(s.take(choice.get(1)));
        assertTrue(s.level() > 1);
    }

    private static void train(Sheet s, Skill skill, int to) {
        while (s.get(skill) < to) {
            s.practise(skill, 20);
        }
    }

    @Test
    void everyPairOpensOnceTheOneBeforeItIsComplete() {
        for (Skill skill : Skill.values()) {
            Sheet s = squire();
            List<Perk> tree = RULES.perks(skill);
            assertEquals(Skill.PERKS, tree.size());
            for (int n = 0; n < tree.size(); n++) {
                assertEquals(0, s.open(skill));
                train(s, skill, Skill.NODE * (n + 1));
                assertEquals(1, s.open(skill), skill + " at " + s.get(skill));
                int pair = n / 2;
                List<Perk> now = tree.stream().filter(s::canTake).toList();
                assertEquals(n % 2 == 0 ? 2 : 1, now.size());
                assertTrue(now.stream().allMatch(p -> p.pair() == pair && s.opens(p) <= s.get(skill)));
                // Whichever is taken first, the other follows.
                assertTrue(s.take(now.getLast()));
            }
            assertEquals(Skill.PERKS, s.taken(skill));
            assertEquals(Skill.MOST, s.get(skill));
        }
    }

    @Test
    void theMomentCountsForThoseWhoKnowHowToUseIt() {
        Sheet s = squire();
        Moment lone = new Moment(1, 1, true, Moment.ARM);
        assertEquals(1, s.edge(RULES, Skill.ONE_HANDED, lone), 1e-9);
        train(s, Skill.ONE_HANDED, 300);
        RULES.perks(Skill.ONE_HANDED).forEach(p -> assertTrue(s.take(p)));
        assertEquals(1 + 0.15 + 0.3 + 0.4, s.edge(RULES, Skill.ONE_HANDED, lone), 1e-9);
        assertEquals(1, s.edge(RULES, Skill.ONE_HANDED, new Moment(3, 0.7, false, Moment.ARM)), 1e-9);
        assertEquals(1.35, s.edge(RULES, Skill.ONE_HANDED, new Moment(3, 0.2, false, Moment.ARM)), 1e-9);
        assertEquals(1, s.edge(RULES, Skill.ARCHERY, lone), 1e-9, "a gift counts for its own skill only");
        train(s, Skill.TWO_HANDED, 75);
        RULES.perks(Skill.TWO_HANDED).stream().limit(3).forEach(s::take);
        assertEquals(1.4, s.edge(RULES, Skill.TWO_HANDED, new Moment(30, 0.7, false, Moment.ARM)), 1e-9);
    }

    @Test
    void spellsGrowWithTheirDiscipline() {
        Sheet s = squire();
        Spell ward = RULES.spells().get("ward");
        Spell star = RULES.spells().get("starfall");
        double before = ward.power(s, RULES);
        assertTrue(ward.isWithin(s));
        assertFalse(star.isWithin(s));
        train(s, Skill.WARDING, 300);
        RULES.perks(Skill.WARDING).forEach(s::take);
        assertTrue(ward.power(s, RULES) > 2.5 * before);
        assertEquals(ward.mana() * 0.8, ward.cost(s, RULES), 1e-9);
        assertEquals(1.5, ward.lasting(s, RULES), 1e-9);
        assertEquals(star.mana(), star.cost(s, RULES), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> ward.measure("harm"));
    }

    @Test
    void everyDisciplineCanBeTakenUpAndMastered() {
        for (Skill school : List.of(Skill.EVOCATION, Skill.RESTORATION, Skill.WARDING, Skill.ALTERATION, Skill.CONJURATION)) {
            List<Spell> all = RULES.spells().values().stream().filter(x -> x.school() == school).toList();
            assertTrue(all.size() >= 3, school + " has " + all.size());
            assertTrue(all.stream().anyMatch(x -> x.needs() == 0), "nobody can start with " + school);
            assertTrue(all.stream().allMatch(x -> RULES.shops().get("tomes").stream().anyMatch(w -> w.spell().equals(x.id()))));
        }
    }

    @Test
    void whoeverSetOutBeforeThereWereNineSkillsCanLearnTheOthers() {
        var tree = new com.google.gson.Gson().toJsonTree(squire()).getAsJsonObject();
        tree.getAsJsonObject("skills").remove("WARDING");
        Sheet old = new com.google.gson.Gson().fromJson(tree, Sheet.class);
        assertEquals(Sheet.UNTRAINED, old.get(Skill.WARDING));
        old.practise(Skill.WARDING, 50);
        assertTrue(old.get(Skill.WARDING) > Sheet.UNTRAINED);
    }

    @Test
    void anOrdinaryPersonFightsByOrdinaryRules() {
        Sheet s = new Sheet(new Creation("Maud", "dynasty:ostrane", "hedge_mage", 1, Map.of(Attribute.INTELLECT, 2, Attribute.WILL, 4)), RULES);
        Prowess p = s.prowess(RULES, Skill.TWO_HANDED);
        assertEquals(1, p.harm(), 1e-9);
        assertEquals(1, p.effort(), 1e-9);
        assertEquals(1, p.stray(), 1e-9);
        assertTrue(squire().prowess(RULES, Skill.ONE_HANDED).harm() > 1.2);
    }

    @Test
    void theWheelSwapsRatherThanDoubles() {
        Sheet s = new Sheet(new Creation("Maud", "dynasty:ostrane", "hedge_mage", 1, Map.of(Attribute.INTELLECT, 2, Attribute.WILL, 4)), RULES);
        assertTrue(s.learn("mend"));
        assertFalse(s.learn("mend"));
        s.arrange(0, "mend");
        assertEquals(List.of("mend", "frost_lance", "firebolt"), s.wheel());
        s.arrange(9, "mend");
        s.arrange(0, "unknown");
        assertEquals(List.of("mend", "frost_lance", "firebolt"), s.wheel());
        assertFalse(s.pay(-1_000_000));
    }

    @Test
    void aPickedSpellStaysUntilAnotherIsPicked() {
        Sheet s = new Sheet(new Creation("Maud", "dynasty:ostrane", "hedge_mage", 1, Map.of(Attribute.INTELLECT, 2, Attribute.WILL, 4)), RULES);
        assertEquals("firebolt", s.ready(), "the first on the wheel until one is picked");
        s.pick("mend");
        assertEquals("firebolt", s.ready(), "what is not on the wheel cannot be picked");
        s.pick("frost_lance");
        s.learn("mend");
        s.arrange(0, "frost_lance");
        assertEquals("frost_lance", s.ready(), "it stays picked wherever it lies on the wheel");
        for (String more : List.of("fourth", "fifth", "sixth", "seventh", "eighth", "ninth")) {
            s.learn(more);
        }
        s.arrange(0, "ninth");
        assertEquals("ninth", s.ready(), "what takes its place is picked in its stead");
        assertEquals("", squire().ready());
    }
}
