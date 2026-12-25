package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Perk;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.work.Enchantment;
import dev.dynasty.rpg.work.Toil;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class CraftsTest {
    private static final RpgContent RULES = SheetTest.RULES;

    @Test
    void anEnchantmentGrowsWithWhoeverLaysIt() {
        Enchantment fire = RULES.enchantments().get("emberbrand");
        Sheet s = SheetTest.squire();
        assertFalse(fire.isWithin(s));
        while (!fire.isWithin(s)) {
            s.practise(Skill.ENCHANTING, 5);
        }
        double first = fire.power(s, RULES);
        assertEquals(1, first, 0.1);
        s.practise(Skill.ENCHANTING, 1e6);
        assertEquals(1 + (Skill.MOST - fire.needs()) / 200.0, fire.power(s, RULES), 1e-9);
        RULES.perks(Skill.ENCHANTING).stream().filter(p -> p.boons().containsKey(Boon.POTENCY)).forEach(s::take);
        assertTrue(fire.power(s, RULES) > 2.4);
    }

    @Test
    void whatIsWrittenOnAPieceIsWhatItDoes() {
        assertEquals("7", RULES.enchantments().get("emberbrand").amount(1));
        assertEquals("5%", RULES.enchantments().get("thirst").amount(1));
        assertEquals("10%", RULES.enchantments().get("thirst").amount(2));
    }

    @Test
    void everythingThatCanBeWornCanBeEnchanted() {
        for (Enchantment.Place p : Enchantment.Place.values()) {
            assertTrue(RULES.enchantments().values().stream().filter(e -> e.place() == p).count() >= 2, p.key());
        }
        assertTrue(RULES.enchantments().values().stream().allMatch(e -> e.needs() < Skill.MOST));
    }

    @Test
    void bothCraftsCanBeLearnedFromNothing() {
        for (Skill k : new Skill[] {Skill.SMITHING, Skill.ENCHANTING}) {
            assertTrue(RULES.toils().values().stream().anyMatch(t -> t.skill() == k && t.needs() == 0 && t.takes().isEmpty()), k.key());
            // The hardest work open at any time, three times a day, reaches the last perk within a season or two of game days, and not in a week.
            Sheet s = SheetTest.squire();
            int days = 0;
            while (s.get(k) < Skill.MOST && days < 1000) {
                Toil t = RULES.toils().values().stream().filter(x -> x.skill() == k && s.get(k) >= x.needs()).max(java.util.Comparator.comparingDouble(Toil::teaches)).orElseThrow();
                for (int i = 0; i < Toil.DAILY; i++) {
                    s.practise(k, t.teaches());
                }
                days++;
                if (days == 7) {
                    assertTrue(s.get(k) >= 25, k + " after a week: " + s.get(k));
                }
            }
            assertTrue(days > 30 && days < 240, k + " takes " + days + " days");
        }
    }

    @Test
    void aDayHoldsOnlySoMuchWork() {
        Saga saga = new Saga();
        saga.toil(Skill.SMITHING, 4);
        saga.toil(Skill.SMITHING, 4);
        saga.toil(Skill.ENCHANTING, 4);
        assertEquals(2, saga.toiled(Skill.SMITHING, 4));
        assertEquals(1, saga.toiled(Skill.ENCHANTING, 4));
        assertEquals(0, saga.toiled(Skill.SMITHING, 5));
        saga.toil(Skill.SMITHING, 5);
        assertEquals(1, saga.toiled(Skill.SMITHING, 5));
        assertEquals(0, saga.toiled(Skill.ENCHANTING, 5));
    }

    @Test
    void everyBoonIsGivenBySomething() {
        for (Boon b : Boon.values()) {
            assertTrue(Arrays.stream(Skill.values()).flatMap(k -> RULES.perks(k).stream()).map(Perk::boons).anyMatch(m -> m.containsKey(b))
                    || RULES.enchantments().values().stream().anyMatch(e -> e.boons().containsKey(b)), b.name());
        }
    }
}
