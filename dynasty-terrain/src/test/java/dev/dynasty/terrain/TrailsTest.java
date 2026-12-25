package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class TrailsTest {
    @Test
    void neighboursWithoutARoadWalkAcross() {
        int shortcuts = 0;
        for (long seed : new long[] {3, 11, 42}) {
            Trails t = Trails.find(Worlds.land(seed));
            System.out.println("seed " + seed + ": " + Arrays.stream(Trails.Kind.values()).map(k -> k + " " + t.all().stream().filter(x -> x.kind() == k).count() + " of "
                    + t.all().stream().filter(x -> x.kind() == k).mapToDouble(Trails.Trail::length).average().orElse(0)).toList());
            shortcuts += (int) t.all().stream().filter(x -> x.kind() == Trails.Kind.SHORTCUT).count();
            assertTrue(t.all().stream().anyMatch(x -> x.kind() == Trails.Kind.HIDEOUT), "nobody finds the way to any hideout");
            assertTrue(t.all().stream().anyMatch(x -> x.kind() == Trails.Kind.DOOR), "nobody finds the way to any door");
        }
        assertTrue(shortcuts >= 3, "only " + shortcuts + " shortcuts in three lands");
    }

    @Test
    void theyKeepTheirFeetDry() {
        LandModel land = Worlds.land(3);
        for (Trails.Trail t : Trails.find(land).all()) {
            int wet = 0;
            for (int i = 0; i < t.x().length; i++) {
                wet += land.lie((int) t.x()[i], (int) t.z()[i])[1];
            }
            // A corner cut across a pond's edge is all that may happen.
            assertTrue(wet <= 1 + t.x().length / 25, t.id() + " goes through water " + wet + " times of " + t.x().length);
        }
    }

    @Test
    void theyAreTheSameEveryTime() {
        LandModel land = Worlds.land(11);
        Trails a = Trails.find(land);
        Trails b = Trails.find(land);
        assertEquals(a.all().stream().map(Trails.Trail::id).toList(), b.all().stream().map(Trails.Trail::id).toList());
        for (int i = 0; i < a.all().size(); i++) {
            assertTrue(Arrays.equals(a.all().get(i).x(), b.all().get(i).x()));
        }
    }

    @Test
    void whatNobodyUsesIsNotWorn() {
        Trails t = Trails.find(Worlds.land(3));
        Trails.Trail way = t.all().getFirst();
        int m = way.x().length / 2;
        int cx = Math.floorDiv((int) way.x()[m], 16);
        int cz = Math.floorDiv((int) way.z()[m], 16);
        double[] use = new double[t.all().size()];
        assertTrue(t.cross(cx, cz));
        assertNull(t.wear(cx, cz, use));
        use[0] = 1;
        float[] worn = t.wear(cx, cz, use);
        int trodden = 0;
        for (float w : worn) {
            trodden += w > 0.9 ? 1 : 0;
        }
        // A band of two or three blocks through a chunk, not a square.
        assertTrue(trodden >= 8 && trodden <= 100, trodden + " columns are worn");
    }
}
