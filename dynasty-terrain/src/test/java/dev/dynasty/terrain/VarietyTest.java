package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** No two towns look alike, neither within a world nor from one world to the next. */
class VarietyTest {
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 11, 27, 58, 101})
    void everyWalledPlaceIsLaidOutInItsOwnWay(long seed) {
        for (SettlementType type : List.of(SettlementType.TOWN, SettlementType.CASTLE)) {
            List<SitePlan> places = of(Worlds.land(seed), type);
            Set<Set<String>> walls = new HashSet<>();
            Set<Integer> grounds = new HashSet<>();
            for (SitePlan p : places) {
                walls.add(walls(p));
                grounds.add(Arrays.hashCode(p.cover()));
            }
            assertEquals(places.size(), grounds.size(), type + "s share a ground plan");
            assertTrue(walls.size() >= places.size() - 1, () -> places.size() + " " + type + "s have " + walls.size() + " courses of walls");
        }
    }

    @Test
    void aNewWorldHasNewTowns() {
        Set<Set<String>> walls = new HashSet<>();
        Set<String> stones = new TreeSet<>();
        int towns = 0;
        for (long seed : new long[] {1, 2, 3, 4, 5}) {
            for (SitePlan p : of(Worlds.land(seed), SettlementType.TOWN)) {
                towns++;
                walls.add(walls(p));
                stones.add(p.look().stone());
            }
        }
        assertTrue(walls.size() > towns * 0.9, walls.size() + " courses of walls for " + towns + " towns");
        assertTrue(stones.size() >= 5, () -> "Towns are built of nothing but " + stones);
    }

    /** Whoever began a campaign earlier finds every house where it was. */
    @ParameterizedTest
    @CsvSource({"1, 1, 223211473", "1, 2, -2106010193", "2, 1, -1155289947", "2, 2, 1547593057", "3, 1, 1009150041", "3, 2, 42692510"})
    void earlierEditionsNeverChange(long seed, int layout, int print) {
        int h = 1;
        for (SitePlan p : Worlds.build(seed, layout).plans()) {
            for (SitePlan.Piece q : p.pieces()) {
                h = 31 * h + Objects.hash(q.blueprint().id(), q.x(), q.y(), q.z(), q.turns());
                assertTrue(q.look().isPlain());
            }
            h = 31 * h + Arrays.hashCode(p.cover());
        }
        assertEquals(print, h);
    }

    private static List<SitePlan> of(LandModel land, SettlementType type) {
        return land.plans().stream().filter(p -> p.info().site().type() == type).toList();
    }

    /** Where walls, towers and gates stand, seen from the middle. */
    private static Set<String> walls(SitePlan plan) {
        Set<String> out = new TreeSet<>();
        for (SitePlan.Piece p : plan.pieces()) {
            if (Set.of("wall", "tower", "gate").contains(p.blueprint().function())) {
                out.add(p.x() - plan.info().site().x() + " " + (p.z() - plan.info().site().z()));
            }
        }
        return out;
    }
}
