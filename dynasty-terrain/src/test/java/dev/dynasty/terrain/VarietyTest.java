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
            List<SitePlan> open = places.stream().filter(p -> walls(p).isEmpty()).toList();
            assertTrue(open.size() <= places.size() / 2, () -> open.size() + " of " + places.size() + " " + type + "s have no wall");
            Set<Set<String>> walls = new HashSet<>();
            Set<Integer> grounds = new HashSet<>();
            for (SitePlan p : places) {
                if (!open.contains(p)) {
                    walls.add(walls(p));
                }
                grounds.add(Arrays.hashCode(p.cover()));
            }
            assertEquals(places.size(), grounds.size(), type + "s share a ground plan");
            assertEquals(places.size() - open.size(), walls.size(), () -> places.size() + " " + type + "s have " + walls.size() + " courses of walls");
        }
    }

    @Test
    void aNewWorldHasNewTowns() {
        Set<Set<String>> walls = new HashSet<>();
        Set<String> stones = new TreeSet<>();
        int towns = 0;
        for (long seed : new long[] {1, 2, 3, 4, 5}) {
            for (SitePlan p : of(Worlds.land(seed), SettlementType.TOWN)) {
                if (!walls(p).isEmpty()) {
                    towns++;
                    walls.add(walls(p));
                }
                stones.add(p.look().stone());
            }
        }
        assertTrue(walls.size() > towns * 0.9, walls.size() + " courses of walls for " + towns + " towns");
        assertTrue(stones.size() >= 5, () -> "Towns are built of nothing but " + stones);
    }

    /** In the third edition only colours changed: every town had the same size, the same square and the same gates. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 11, 27, 58, 101})
    void placesDifferInSizeAndShape(long seed) {
        LandModel land = Worlds.land(seed);
        List<Long> houses = of(land, SettlementType.TOWN).stream().map(p -> count(p, "housing")).sorted().toList();
        assertTrue(houses.getLast() >= 2.5 * houses.getFirst(), () -> "Towns have " + houses + " houses");
        for (SettlementType type : List.of(SettlementType.TOWN, SettlementType.CASTLE)) {
            List<SitePlan> places = of(land, type);
            List<Integer> widths = places.stream().map(p -> width(p)).sorted().toList();
            assertTrue(widths.getLast() >= 1.4 * widths.getFirst(), () -> type + "s are " + widths + " wide");
            Set<String> kinds = new TreeSet<>();
            for (SitePlan p : places) {
                String gate = p.pieces().stream().map(q -> q.blueprint().id()).filter(q -> q.contains("gatehouse")).findFirst().orElse("open");
                kinds.add(gate + (Arrays.binarySearch(sorted(p.cover()), (byte) Ground.MOAT.ordinal()) >= 0 ? " moat" : ""));
            }
            assertTrue(kinds.size() >= 4, () -> type + "s are entered by " + kinds);
        }
        Set<String> keeps = new TreeSet<>();
        for (SitePlan p : of(land, SettlementType.CASTLE)) {
            p.pieces().stream().map(q -> q.blueprint().id()).filter(q -> q.contains("/keep")).forEach(keeps::add);
        }
        assertTrue(keeps.size() >= 3, () -> "Castles have " + keeps);
    }

    private static byte[] sorted(byte[] of) {
        byte[] out = of.clone();
        Arrays.sort(out);
        return out;
    }

    private static long count(SitePlan p, String function) {
        return p.pieces().stream().filter(q -> q.blueprint().function().equals(function)).count();
    }

    /** From the westernmost building to the easternmost. */
    private static int width(SitePlan p) {
        return p.pieces().stream().mapToInt(SitePlan.Piece::maxX).max().orElseThrow() - p.pieces().stream().mapToInt(SitePlan.Piece::x).min().orElseThrow() + 1;
    }

    /** Whoever began a campaign earlier finds every house where it was. */
    @ParameterizedTest
    @CsvSource({"1, 1, 223211473", "1, 2, -2106010193", "2, 1, -1155289947", "2, 2, 1547593057", "3, 1, 1009150041", "3, 2, 42692510",
            "1, 3, -979590578", "2, 3, -1430434572", "3, 3, -1556660165"})
    void earlierEditionsNeverChange(long seed, int layout, int print) {
        int h = 1;
        for (SitePlan p : Worlds.build(seed, layout).plans()) {
            for (SitePlan.Piece q : p.pieces()) {
                h = 31 * h + Objects.hash(q.blueprint().id(), q.x(), q.y(), q.z(), q.turns());
                assertTrue(layout > 2 || q.look().isPlain());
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
