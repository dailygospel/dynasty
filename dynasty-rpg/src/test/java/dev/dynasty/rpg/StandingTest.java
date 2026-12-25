package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.Trait;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.standing.Opinion;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.standing.Standing;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StandingTest {
    @Test
    void rankFollowsRenownAndOath() {
        assertEquals(Rank.WANDERER, Rank.of(49, false, false, false));
        assertEquals(Rank.SELLSWORD, Rank.of(50, false, false, false));
        assertEquals(Rank.SELLSWORD, Rank.of(500, false, false, false), "fame alone makes nobody a vassal");
        assertEquals(Rank.VASSAL, Rank.of(0, true, false, false));
        assertEquals(Rank.LORD, Rank.of(0, true, true, false));
        assertEquals(Rank.SOVEREIGN, Rank.of(0, true, true, true));
        assertEquals(Rank.SELLSWORD, Rank.of(500, false, true, false), "a castle one no longer holds makes no lord");
        assertEquals(8, Rank.SELLSWORD.soldiers());
    }

    @Test
    void whoeverLeavesEarlyLosesHonour() {
        Standing s = new Standing();
        assertFalse(s.serve(5), "nobody to be grateful");
        s.enlist(2, 10);
        assertTrue(s.isHired() && s.serve(5));
        assertEquals(5, s.influence());
        assertEquals(Standing.DESERTION, s.discharge(15));
        assertEquals(-Standing.DESERTION, s.honour());
        s.enlist(2, 20);
        assertEquals(0, s.merit());
        assertEquals(0, s.discharge(20 + Standing.TERM));
        assertEquals(-Standing.DESERTION, s.honour());
        assertEquals(-1, s.crown());
    }

    @Test
    void breakingAnOathIsDearAndKeepingItIsNot() {
        Standing s = new Standing();
        s.enlist(1, 0);
        s.swear(1, 40, 3);
        assertTrue(s.isSworn() && !s.isHired());
        assertEquals(0, s.honour());
        assertEquals(0, s.discharge(4), "a vassal is not discharged");
        assertThrows(IllegalStateException.class, () -> s.enlist(2, 5));
        s.swear(2, 40, 9);
        assertEquals(-Standing.PERJURY, s.honour());
        assertEquals(2, s.crown());
    }

    @Test
    void influenceIsNeverOwed() {
        Standing s = new Standing();
        assertTrue(s.influence(30));
        assertFalse(s.influence(-31));
        assertEquals(30, s.influence());
        s.regard(4, 300);
        assertEquals(Standing.MOST, s.regard(4));
        s.honour(-900);
        assertEquals(-Standing.MOST, s.honour());
    }

    @Test
    void lordsJudgeByTheirOwnCharacter() {
        int plain = Opinion.of(0, Set.of(), 50, 0, false);
        assertTrue(Opinion.of(0, Set.of(Trait.HONOURABLE), 50, 0, false) > plain);
        assertEquals(0, Opinion.of(0, Set.of(Trait.CRUEL), 50, 0, false));
        assertTrue(Opinion.of(0, Set.of(), 0, 0, true) > 0);
        assertEquals(Opinion.Mood.WARM, Opinion.mood(40));
        assertEquals(Opinion.Mood.COLD, Opinion.mood(-20));
        assertEquals(Opinion.Mood.COOL, Opinion.mood(0));
        assertTrue(Opinion.gift(Set.of(Trait.GREEDY), 10) > Opinion.gift(Set.of(Trait.HONOURABLE), 10));
        assertTrue(Opinion.gift(Set.of(), 50) > Opinion.gift(Set.of(), 10));
        assertTrue(Opinion.gift(Set.of(Trait.GREEDY), 1_000_000) <= 15, "nobody is bought outright");
    }

    @Test
    void approvalLastsAfterParting() {
        Saga s = new Saga();
        CompanionProfile brannoc = SheetTest.RULES.companions().get("brannoc");
        assertEquals(CompanionProfile.STEP, brannoc.feels(CompanionProfile.Leaning.MERCY));
        assertEquals(-CompanionProfile.STEP, brannoc.feels(CompanionProfile.Leaning.LOYALTY));
        assertEquals(0, brannoc.feels(CompanionProfile.Leaning.LEARNING));
        s.approve("brannoc", CompanionProfile.STEP);
        assertTrue(s.approval("brannoc") >= CompanionProfile.TRUST, "one good deed opens a door");
        s.spend("lord/3/court/0", 4);
        assertTrue(s.isSpent("lord/3/court/0", 4 + Saga.PATIENCE - 1));
        assertFalse(s.isSpent("lord/3/court/0", 4 + Saga.PATIENCE));
    }
}
