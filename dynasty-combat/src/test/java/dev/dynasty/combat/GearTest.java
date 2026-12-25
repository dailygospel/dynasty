package dev.dynasty.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class GearTest {
    private static final CombatContent CONTENT = CombatContent.loadBundled();
    private static final Armour BARE = CONTENT.armour("none");

    private static Armour set(String kind, Grade grade) {
        Optional<Gear.Piece> p = Optional.of(CONTENT.gear(kind, grade));
        return Gear.worn(BARE, p, p);
    }

    @Test
    void aPlainSetProtectsLikeThatOfASoldier() {
        for (String kind : Gear.KINDS) {
            Armour soldier = CONTENT.armour(kind);
            for (DamageType t : DamageType.values()) {
                assertEquals(soldier.resistance(t), set(kind, Grade.PLAIN).resistance(t), 1e-9, kind + " against " + t);
            }
            assertEquals(soldier.poise(), set(kind, Grade.PLAIN).poise(), 1e-9, kind);
        }
    }

    @Test
    void nothingWornIsNothingStopped() {
        Armour none = Gear.worn(BARE, Optional.empty(), Optional.empty());
        assertTrue(none.resistances().isEmpty());
        assertEquals(BARE.poise(), none.poise(), 1e-9);
        assertEquals(1, Gear.effort(Optional.empty(), Optional.empty()));
    }

    @Test
    void everyGradeIsBetterAndNoneMakesInvulnerable() {
        for (String kind : Gear.KINDS) {
            for (Grade g : Grade.values()) {
                Armour here = set(kind, g);
                here.resistances().values().forEach(r -> assertTrue(r <= Armour.MOST));
                assertEquals(0, here.resistance(DamageType.FIRE), "steel does nothing against fire");
                g.next().ifPresent(n -> {
                    Damage blow = CONTENT.weapon("arming_sword").damage();
                    assertTrue(blow.against(set(kind, n)) < blow.against(here), kind + " " + n);
                    assertTrue(set(kind, n).poise() > here.poise(), kind + " " + n);
                });
            }
        }
    }

    @Test
    void weaponsAndShieldsGetBetterByTheGrade() {
        for (Grade g : Grade.values()) {
            g.next().ifPresent(n -> {
                CONTENT.weapons().values().stream().filter(w -> w.damage().total() > 0)
                        .forEach(w -> assertTrue(n.make(w).damage().total() > g.make(w).damage().total(), w.id()));
                CONTENT.shields().values().forEach(s -> assertTrue(n.make(s).stability() > g.make(s).stability()));
            });
        }
        assertEquals(Optional.empty(), Grade.MASTERWORK.next());
        assertEquals(Grade.PLAIN, Grade.of(-3));
        assertEquals(Optional.empty(), Grade.CROWNFORGED.next(), "nobody makes it any better than that");
        assertEquals(Grade.CROWNFORGED, Grade.of(99));
        CONTENT.weapons().values().stream().filter(w -> w.damage().total() > 0).forEach(w -> assertTrue(Grade.CROWNFORGED.make(w).damage().total() > Grade.MASTERWORK.make(w).damage().total(), w.id()));
    }

    @Test
    void steelIsHeavyAndClothIsNot() {
        double last = 1;
        for (String kind : Gear.KINDS) {
            Optional<Gear.Piece> p = Optional.of(CONTENT.gear(kind, Grade.PLAIN));
            double effort = Gear.effort(p, p);
            assertTrue(effort >= last, kind);
            last = effort;
        }
        assertEquals(1.14, last, 1e-9);
        assertEquals(1.14, Prowess.ORDINARY.burdened(last).effort(), 1e-9);
        assertEquals(20, Prowess.ORDINARY.nourished(20).burdened(last).breath(), 1e-9, "armour takes nothing from a good meal");
    }
}
