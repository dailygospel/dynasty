package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.worldgen.PointOfInterest;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What lies under the land must be whole, buried and worth the walk, on every continent. */
class DelvesTest {
    private static int low(SitePlan.Piece p) {
        return p.y() - p.blueprint().sink();
    }

    private static boolean meet(SitePlan.Piece a, SitePlan.Piece b) {
        return a.x() <= b.maxX() && b.x() <= a.maxX() && a.z() <= b.maxZ() && b.z() <= a.maxZ()
                && low(a) < low(b) + b.blueprint().height() && low(b) < low(a) + a.blueprint().height();
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void nearlyEveryPlaceOfInterestIsDug(long seed) {
        LandModel land = Worlds.land(seed);
        long wanted = land.map().pointsOfInterest().stream().filter(p -> Delves.style(p.kind()) != null).count();
        assertTrue(land.delves().size() >= wanted * 0.85, () -> land.delves().size() + " of " + wanted);
        for (String kind : List.of("vault", "barrow", "lair", "well", "crypt")) {
            assertTrue(land.delves().stream().anyMatch(d -> d.kind().equals(kind)), kind);
        }
        for (int tier = 1; tier <= Delve.TIERS; tier++) {
            int t = tier;
            assertTrue(land.delves().stream().anyMatch(d -> d.tier() == t), "tier " + t);
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void theStoryOfTheCrownFindsItsPlaces(long seed) {
        LandModel land = Worlds.land(seed);
        java.util.Map<Sundered, Delve> cast = Sundered.cast(land.delves(), java.util.Map.of(), 0, 0);
        assertEquals(Sundered.values().length, cast.size());
        assertEquals(cast.size(), cast.values().stream().map(Delve::place).distinct().count(), "two parts of the story in one place");
        assertEquals("vault", cast.get(Sundered.IMPERIAL).kind());
        assertEquals("barrow", cast.get(Sundered.BARROW).kind());
        assertTrue(cast.get(Sundered.HEART).tier() > cast.get(Sundered.IMPERIAL).tier(), "it ends no harder than it begins");
        // Whoever has begun goes on where they were, whatever became of the rest.
        Delve well = cast.get(Sundered.WELL);
        List<Delve> left = land.delves().stream().filter(d -> d.place() != cast.get(Sundered.BARROW).place()).toList();
        java.util.Map<Sundered, Delve> later = Sundered.cast(left, java.util.Map.of(Sundered.WELL, well.place()), 5000, 5000);
        assertEquals(well, later.get(Sundered.WELL));
        assertEquals(Sundered.values().length, later.size());
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void roomsHangTogetherAndStayUnderTheGround(long seed) {
        LandModel land = Worlds.land(seed);
        List<SitePlan.Piece> before = new java.util.ArrayList<>();
        for (Delve d : land.delves()) {
            for (Delve.Room r : d.rooms()) {
                assertTrue(before.stream().noneMatch(o -> meet(r.piece(), o)), () -> seed + "/" + d.place() + ": " + r + " runs into another place");
            }
            d.rooms().forEach(r -> before.add(r.piece()));
            String name = seed + "/" + d.place() + " " + d.kind();
            assertEquals("mouth", d.rooms().getFirst().sort(), name);
            for (String sort : List.of("hall", "riddle", "lord")) {
                assertEquals(1, d.rooms().stream().filter(r -> r.sort().equals(sort)).count(), name + " " + sort);
            }
            assertTrue(d.rooms().stream().anyMatch(r -> r.sort().equals("store")), name + " has nothing off the way");
            assertEquals(d.rooms().size() - 1, d.arches().size(), name);
            Set<Spot> out = new HashSet<>();
            for (Delve.Room r : d.rooms()) {
                out.addAll(r.spots("way/out"));
                for (Delve.Room o : d.rooms()) {
                    assertFalse(o.number() > r.number() && meet(r.piece(), o.piece()), name + ": " + r + " runs into " + o);
                }
                if (r.number() > 0) {
                    Spot in = r.spots("way/in").getFirst();
                    int dx = in.side() == 1 ? -1 : in.side() == 3 ? 1 : 0;
                    int dz = in.side() == 0 ? 1 : in.side() == 2 ? -1 : 0;
                    assertTrue(out.contains(new Spot(in.x() + dx, in.y(), in.z() + dz, in.side() + 2 & 3)), name + ": nothing leads to " + r.sort() + " " + r.number());
                    int roof = low(r.piece()) + r.piece().blueprint().height() - 1;
                    for (int z = r.piece().z(); z <= r.piece().maxZ(); z += 3) {
                        for (int x = r.piece().x(); x <= r.piece().maxX(); x += 3) {
                            int top = land.chunk(x >> 4, z >> 4).ground((z & 15) << 4 | x & 15);
                            assertTrue(top >= roof + 1, name + ": " + r.sort() + " looks out of the ground");
                        }
                    }
                }
            }
            Spot step = d.step();
            LandChunk c = land.chunk(step.x() >> 4, step.z() >> 4);
            assertEquals(d.y(), c.ground((step.z() & 15) << 4 | step.x() & 15), name + ": the door hangs in the air");
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {3})
    void theSameWorldIsDugTheSameWay(long seed) {
        assertEquals(Worlds.land(seed).delves(), Worlds.build(seed).delves());
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2})
    void oldHalfBuiltWorldsHaveThemToo(long seed) {
        LandModel land = Worlds.build(seed, 1);
        assertFalse(land.delves().isEmpty());
        assertTrue(land.map().pointsOfInterest().get(land.delves().getFirst().place()).kind() != PointOfInterest.Kind.RUIN);
    }
}
