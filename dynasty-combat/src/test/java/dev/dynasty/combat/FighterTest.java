package dev.dynasty.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The rules of a fight, one at a time. */
class FighterTest {
    private static final CombatContent CONTENT = Duel.CONTENT;

    private static Fighter with(String weapon, String shield, String armour) {
        return new Fighter(CONTENT.rules(), new Loadout(CONTENT.weapon(weapon),
                Optional.ofNullable(shield).map(CONTENT.shields()::get), CONTENT.armour(armour)));
    }

    private static Fighter swordsman() {
        return with("arming_sword", "round_shield", "cloth");
    }

    private static void ticks(Fighter f, int n) {
        for (int i = 0; i < n; i++) {
            f.tick();
        }
    }

    private static Blow light(double angle) {
        return new Blow(new Damage(Map.of(DamageType.SLASH, 20.0)), 10, 30, false, false, angle);
    }

    private static void swingUntilCutting(Fighter f, Direction d, boolean heavy) {
        f.press(d);
        if (!heavy) {
            f.release();
        }
        for (int i = 0; i < 80 && !f.isCutting(); i++) {
            f.tick();
            if (f.act() == Act.STRIKE && f.move().heavy()) {
                f.release();
            }
        }
        assertTrue(f.isCutting());
    }

    @Test
    void armourStopsItsShareOfEachDamageType() {
        Armour mail = CONTENT.armour("mail");
        Damage d = new Damage(Map.of(DamageType.SLASH, 20.0, DamageType.PIERCE, 8.0));
        assertEquals(20 * 0.55 + 8 * 0.75, d.against(mail), 1e-9);
        assertEquals(28, d.against(CONTENT.armour("none")), 1e-9);
        assertEquals(DamageType.SLASH, d.mainType());
        assertThrows(IllegalArgumentException.class, () -> new Armour("x", Map.of(DamageType.SLASH, 0.95), 10));
    }

    @Test
    void lightAttackRunsFromWindupToRecoveryAndCostsStaminaOnce() {
        Fighter f = swordsman();
        f.press(Direction.NONE);
        f.release();
        f.tick();
        assertEquals(Act.STRIKE, f.act());
        assertTrue(f.isWindingUp());
        assertEquals(Fighter.STAMINA, f.stamina());
        Move m = f.move();
        assertFalse(m.heavy());
        int cutting = 0;
        for (int i = 0; i < m.length() + 2; i++) {
            f.tick();
            cutting += f.isCutting() ? 1 : 0;
        }
        assertEquals(m.activeEnd() - m.activeStart(), cutting);
        assertEquals(Act.READY, f.act());
        assertEquals(Fighter.STAMINA - m.stamina(), f.stamina(), 5);
    }

    @Test
    void movementChoosesTheAttack() {
        Moveset moves = CONTENT.weapon("arming_sword").moves();
        for (Direction d : Direction.values()) {
            Fighter f = swordsman();
            f.press(d);
            f.tick();
            assertEquals(moves.light(d, 0), f.move());
        }
    }

    @Test
    void holdingTheButtonTurnsALightAttackIntoAHeavyOneThatHitsHarderTheLongerItIsHeld() {
        Fighter quick = swordsman();
        swingUntilCutting(quick, Direction.NONE, true);
        assertTrue(quick.move().heavy());
        Fighter slow = swordsman();
        slow.press(Direction.NONE);
        ticks(slow, 25);
        assertTrue(slow.isHolding());
        slow.release();
        while (!slow.isCutting()) {
            slow.tick();
        }
        assertTrue(slow.blow(0).damage().total() > quick.blow(0).damage().total());
        assertTrue(slow.drainEvents().stream().anyMatch(FightEvent.WoundUp.class::isInstance));
    }

    @Test
    void oneSwingStrikesEachVictimOnce() {
        Fighter f = swordsman();
        assertFalse(f.claim("nobody swings yet"));
        swingUntilCutting(f, Direction.NONE, false);
        assertTrue(f.claim("a"));
        assertFalse(f.claim("a"));
        assertTrue(f.claim("b"));
        f.tick();
        assertFalse(f.claim("a"));
        ticks(f, 40);
        swingUntilCutting(f, Direction.NONE, false);
        assertTrue(f.claim("a"));
    }

    @Test
    void outsideASwingThereIsNoBlow() {
        assertThrows(IllegalStateException.class, () -> swordsman().blow(0));
    }

    @Test
    void emptyLungsAllowNeitherAttackNorDashUntilTheyFill() {
        Fighter f = swordsman();
        for (int i = 0; i < 400 && !f.isExhausted(); i++) {
            f.press(Direction.NONE);
            f.release();
            f.tick();
        }
        assertTrue(f.isExhausted());
        ticks(f, 30);
        f.press(Direction.NONE);
        f.release();
        f.tick();
        assertEquals(Act.READY, f.act());
        f.dodge(Direction.LEFT);
        f.tick();
        assertEquals(Act.READY, f.act());
        ticks(f, 80);
        assertFalse(f.isExhausted());
        f.dodge(Direction.LEFT);
        f.tick();
        assertEquals(Act.DODGE, f.act());
    }

    @Test
    void runningTakesBreathUntilNoneIsLeft() {
        Fighter f = swordsman();
        f.run(true);
        ticks(f, 100);
        assertEquals(Fighter.STAMINA - 100 * Fighter.RUN_COST, f.stamina(), 1e-9);
        int far = 100;
        for (; far < 1000 && !f.isExhausted(); far++) {
            f.tick();
        }
        assertTrue(far >= 15 * 20 && far <= 20 * 20, "ran for " + far + " ticks");
        assertTrue(f.drainEvents().stream().anyMatch(FightEvent.Exhausted.class::isInstance));
        // Whoever keeps trying gets their breath back all the same.
        ticks(f, 70);
        assertFalse(f.isExhausted());
        Fighter laden = swordsman();
        laden.prowess(Prowess.ORDINARY.burdened(1.5));
        laden.run(true);
        ticks(laden, 100);
        assertEquals(Fighter.STAMINA - 150 * Fighter.RUN_COST, laden.stamina(), 1e-9);
    }

    @Test
    void aDashIsFeltForAWhileAndFourInARowAreTooMany() {
        Fighter f = swordsman();
        f.dodge(Direction.LEFT);
        ticks(f, 20);
        assertEquals(Fighter.STAMINA - Fighter.DODGE_COST, f.stamina(), 1e-9);
        ticks(f, 60);
        assertEquals(Fighter.STAMINA, f.stamina(), 1e-9);
        for (int i = 0; i < 4; i++) {
            assertFalse(f.isExhausted());
            f.dodge(Direction.LEFT);
            ticks(f, Fighter.DODGE + 1);
        }
        assertTrue(f.isExhausted());
    }

    @Test
    void aRaisedShieldStopsWhatComesFromTheFrontAndCostsStamina() {
        Fighter f = swordsman();
        f.guard(true);
        ticks(f, 20);
        Outcome front = f.receive(light(20));
        assertEquals(Outcome.Result.BLOCKED, front.result());
        assertEquals(0, front.health(), 1e-9);
        assertTrue(f.stamina() < Fighter.STAMINA);
        Outcome back = f.receive(light(170));
        assertEquals(Outcome.Result.HIT, back.result());
        assertTrue(back.health() > 20 * 0.95, "a blow in the back hurts more: " + back.health());
    }

    @Test
    void aBladeAloneLetsSomeDamageThroughAndNoArrowStopsAtIt() {
        Fighter f = with("greatsword", "round_shield", "none");
        assertTrue(f.loadout().shield().isEmpty(), "two hands leave none for a shield");
        f.guard(true);
        ticks(f, 20);
        Outcome o = f.receive(light(0));
        assertEquals(Outcome.Result.BLOCKED, o.result());
        assertTrue(o.health() > 0 && o.health() < 5);
        assertEquals(Outcome.Result.HIT, f.receive(new Blow(light(0).damage(), 5, 10, false, true, 0)).result());
    }

    @Test
    void aGuardRaisedAtTheLastMomentTurnsTheBlowAndThrowsTheAttackerOpen() {
        Fighter attacker = swordsman();
        Fighter f = swordsman();
        ticks(f, 20);
        swingUntilCutting(attacker, Direction.NONE, false);
        f.guard(true);
        f.tick();
        assertTrue(f.isPerfectNow());
        assertEquals(Outcome.Result.PERFECT_BLOCK, f.receive(attacker.blow(0)).result());
        attacker.deflected();
        assertEquals(Act.REEL, attacker.act());
        double open = attacker.receive(light(0)).health();
        assertTrue(open > 20 * 0.95 * 1.5, "reeling must be worth something: " + open);
    }

    @Test
    void flutteringTheGuardDoesNotTurnBlows() {
        Fighter f = swordsman();
        ticks(f, 20);
        f.guard(true);
        ticks(f, 3);
        f.guard(false);
        ticks(f, 2);
        f.guard(true);
        f.tick();
        assertEquals(Act.GUARD, f.act());
        assertFalse(f.isPerfectNow());
    }

    @Test
    void aTiredGuardBreaks() {
        Fighter f = swordsman();
        f.guard(true);
        ticks(f, 20);
        Outcome o = null;
        for (int i = 0; i < 12 && f.act() == Act.GUARD; i++) {
            o = f.receive(light(0));
        }
        assertNotNull(o);
        assertEquals(Outcome.Result.GUARD_BROKEN, o.result());
        assertTrue(o.health() > 0);
        assertEquals(Act.REEL, f.act());
    }

    @Test
    void aDashPassesThroughAStrikeForAMomentOnly() {
        Fighter f = swordsman();
        f.dodge(Direction.LEFT);
        ticks(f, 3);
        assertEquals(Outcome.Result.EVADED, f.receive(light(0)).result());
        ticks(f, Fighter.DODGE - 3);
        assertEquals(Outcome.Result.HIT, f.receive(light(0)).result());
    }

    @Test
    void batteringStaggersButNotForever() {
        Fighter f = swordsman();
        Outcome o = null;
        int blows = 0;
        while (o == null || !o.staggered()) {
            o = f.receive(light(0));
            blows++;
        }
        assertEquals(Math.ceil(CONTENT.armour("cloth").poise() / 10), blows);
        assertEquals(Act.STAGGER, f.act());
        for (int i = 0; i < 6; i++) {
            assertFalse(f.receive(light(0)).staggered(), "nobody is kept off balance for good");
        }
    }

    @Test
    void aBlockedBladeCannotFollowUpEarly() {
        Fighter f = swordsman();
        swingUntilCutting(f, Direction.NONE, false);
        Move m = f.move();
        f.rebuffed();
        while (f.actTick() < m.length() - 1) {
            f.press(Direction.NONE);
            f.release();
            f.tick();
            assertEquals(m, f.move());
        }
    }

    @Test
    void theBowShootsStraighterTheFurtherItIsDrawn() {
        Fighter f = with("hunting_bow", null, "cloth");
        f.press(Direction.NONE);
        ticks(f, 10);
        double early = f.spread();
        ticks(f, 15);
        assertEquals(1, f.drawn(), 1e-9);
        assertTrue(f.spread() < early / 3);
        f.release();
        f.tick();
        List<FightEvent> events = f.drainEvents();
        FightEvent.Loosed loosed = events.stream().filter(FightEvent.Loosed.class::isInstance).map(FightEvent.Loosed.class::cast)
                .findFirst().orElseThrow();
        assertEquals(1, loosed.power(), 1e-9);
        assertEquals(Act.LOOSE, f.act());
    }

    @Test
    void changingWeaponsDropsTheSwing() {
        Fighter f = swordsman();
        swingUntilCutting(f, Direction.NONE, false);
        f.equip(with("greatsword", null, "cloth").loadout());
        assertEquals(Act.READY, f.act());
        assertFalse(f.isCutting());
    }

    private static Casting bolt() {
        return Casting.of("firebolt", CONTENT.rules().clips().get("cast_bolt"), 0.6);
    }

    @Test
    void aSpellLeavesTheHandOnceAndCanBeLost() {
        Fighter f = swordsman();
        f.cast(bolt());
        f.tick();
        assertEquals(Act.CAST, f.act());
        ticks(f, bolt().release() - 1);
        assertEquals(0, f.drainEvents().stream().filter(FightEvent.Cast.class::isInstance).count());
        ticks(f, bolt().length());
        assertEquals(1, f.drainEvents().stream().filter(FightEvent.Cast.class::isInstance).count());
        assertEquals(Act.READY, f.act());
        f.cast(bolt());
        ticks(f, 3);
        f.receive(new Blow(new Damage(Map.of(DamageType.SLASH, 5.0)), 500, 0, false, false, 0));
        ticks(f, 40);
        assertEquals(0, f.drainEvents().stream().filter(FightEvent.Cast.class::isInstance).count(), "a stagger breaks the spell");
    }

    @Test
    void prowessBendsTheRules() {
        Fighter plain = swordsman();
        Fighter gifted = swordsman();
        gifted.prowess(new Prowess(1.5, 1, 0.5, 0.5, 0.5, 2, 0.6, 20, 2, 0.5, 0));
        swingUntilCutting(plain, Direction.NONE, false);
        swingUntilCutting(gifted, Direction.NONE, false);
        assertEquals(1.5, gifted.blow(0).damage().total() / plain.blow(0).damage().total(), 1e-9);
        assertEquals(2, gifted.blow(0).guardDamage() / plain.blow(0).guardDamage(), 1e-9);
        assertEquals(0.5, (Fighter.STAMINA - gifted.stamina()) / (Fighter.STAMINA - plain.stamina()), 1e-9);
        Fighter archer = with("hunting_bow", null, "cloth");
        archer.prowess(gifted.prowess());
        archer.press(Direction.NONE);
        ticks(archer, 1 + Fighter.FULL_DRAW / 2);
        assertEquals(1, archer.drawn(), 1e-9);
    }

    @Test
    void aGoodMealDeepensTheBreathUntilItIsUsedUp() {
        Fighter f = swordsman();
        f.prowess(Prowess.ORDINARY.nourished(20));
        assertEquals(Fighter.STAMINA, f.stamina(), "breath is caught, not given");
        ticks(f, 60);
        assertEquals(Fighter.STAMINA + 20, f.stamina(), 1e-9);
        f.prowess(Prowess.ORDINARY);
        assertEquals(Fighter.STAMINA, f.stamina(), 1e-9);
    }

    @Test
    void theAnswerToATurnedBlowHitsHarder() {
        Fighter f = swordsman();
        f.prowess(new Prowess(1, 1, 1, 1, 1, 1, 0.6, 0, 1, 1, 0));
        ticks(f, 20);
        f.guard(true);
        ticks(f, 2);
        assertEquals(Outcome.Result.PERFECT_BLOCK, f.receive(light(0)).result());
        f.guard(false);
        swingUntilCutting(f, Direction.NONE, false);
        Fighter plain = swordsman();
        swingUntilCutting(plain, Direction.NONE, false);
        assertEquals(1.6, f.blow(0).damage().total() / plain.blow(0).damage().total(), 1e-9);
    }
}
