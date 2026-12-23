package dev.dynasty.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.anim.Pose;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/** The blade is where the animation shows it, and meets what it should. */
class SwingTest {
    private static final Swing.Stand SOUTH = new Swing.Stand(0, 0, 0, 0, 0, 1);

    private static List<Move> moves() {
        List<Move> all = new ArrayList<>();
        for (Weapon w : Duel.CONTENT.weapons().values()) {
            if (w.type() != WeaponClass.BOW) {
                all.addAll(w.moves().sweeps());
                all.addAll(List.of(w.moves().advance(), w.moves().retreat(), w.moves().heavy()));
            }
        }
        return all;
    }

    private static boolean meets(Weapon w, Move m, Swing.Stand stand, Box box) {
        Swing.Blade last = null;
        for (int i = m.activeStart() * Swing.STEPS; i <= m.activeEnd() * Swing.STEPS; i++) {
            Pose pose = m.clip().sample(i / (double) Swing.STEPS / Move.TICKS, new Pose()).aim((float) stand.pitch());
            Swing.Blade b = Swing.striking(pose, m.hand(), w, stand);
            if (last != null && Swing.contact(last, b, box, w.girth()) != null) {
                return true;
            }
            last = b;
        }
        return false;
    }

    @Test
    void everyAttackReachesSomebodyInFrontAndNobodyBehind() {
        for (Weapon w : Duel.CONTENT.weapons().values()) {
            if (w.type() == WeaponClass.BOW) {
                continue;
            }
            List<Move> all = new ArrayList<>(w.moves().sweeps());
            all.addAll(List.of(w.moves().advance(), w.moves().retreat(), w.moves().heavy()));
            for (Move m : all) {
                String what = w.id() + " " + m.id();
                assertTrue(meets(w, m, SOUTH, Box.standing(0, 0, 1.1, 0.6, 1.8)), what + " misses somebody right in front");
                assertTrue(meets(w, m, SOUTH, Box.standing(0, 0, 0.75, 0.6, 1.8)), what + " passes through somebody who stands chest to chest");
                assertTrue(!meets(w, m, SOUTH, Box.standing(0, 0, -1.4, 0.6, 1.8)), what + " strikes behind");
                assertTrue(!meets(w, m, SOUTH, Box.standing(0, 0, w.couched() ? 5.3 : 4, 0.6, 1.8)), what + " reaches too far");
            }
        }
    }

    @Test
    void theBladeTurnsWithTheFighter() {
        Weapon w = Duel.CONTENT.weapon("arming_sword");
        Move m = w.moves().heavy();
        for (int yaw = 0; yaw < 360; yaw += 45) {
            double r = Math.toRadians(yaw);
            Box ahead = Box.standing(-Math.sin(r) * 1.2, 0, Math.cos(r) * 1.2, 0.6, 1.8);
            assertTrue(meets(w, m, new Swing.Stand(0, 0, 0, yaw, 0, 1), ahead), "yaw " + yaw);
        }
    }

    /** Between two steps the blade's tip must not jump further than a body is wide. */
    @Test
    void theStepsAreFineEnough() {
        Weapon w = Duel.CONTENT.weapon("greatsword");
        for (Move m : moves()) {
            Vector3d last = null;
            for (int i = m.activeStart() * Swing.STEPS; i <= m.activeEnd() * Swing.STEPS; i++) {
                Vector3d tip = Swing.blade(m, i / (double) Swing.STEPS / Move.TICKS, w, SOUTH).tip();
                if (last != null) {
                    assertTrue(tip.distance(last) < 0.6, m.id() + " jumps " + tip.distance(last));
                }
                last = tip;
            }
        }
    }

    @Test
    void contactFindsTheNearSideOfTheBox() {
        Swing.Blade a = new Swing.Blade(new Vector3d(-1, 1, 1), new Vector3d(-1, 1, 1));
        Swing.Blade b = new Swing.Blade(new Vector3d(1, 1, 1), new Vector3d(1, 1, 1));
        Vector3d hit = Swing.contact(a, b, Box.standing(0, 0, 1, 0.6, 2), 0);
        assertNotNull(hit);
        assertEquals(-0.3, hit.x, 1e-6);
        assertNull(Swing.contact(a, b, Box.standing(0, 0, 3, 0.6, 2), 0));
    }
}
