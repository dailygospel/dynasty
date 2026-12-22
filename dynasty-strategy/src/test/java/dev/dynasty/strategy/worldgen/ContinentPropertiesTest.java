package dev.dynasty.strategy.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.Worlds;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.StateView;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.ShrinkingMode;
import net.jqwik.api.constraints.IntRange;

/** Rules every generated continent must satisfy, whatever the seed. */
class ContinentPropertiesTest {
    @Property(tries = 40, shrinking = ShrinkingMode.OFF)
    void everyContinentIsSound(@ForAll long seed, @ForAll @IntRange(min = 3, max = 8) int kingdoms,
                               @ForAll @IntRange(min = 4, max = 8) int size) {
        Genesis g = Genesis.create(new CampaignSettings(seed, size * 1024, kingdoms, 30, Difficulty.STANDARD), Worlds.CONTENT);
        ContinentMap map = g.map();
        oceanSurroundsTheMap(map);
        regionsAreWhole(map);
        riversRunDownhill(map);
        settlementsStandOnDryLand(map);
        roadsReachEverywhere(map);
        placesAreSpread(map, g.state());
        int standing = g.state().standingKingdoms().size();
        assertTrue(Math.abs(standing - kingdoms) <= 1, "founded " + kingdoms + ", standing " + standing);
    }

    private static void oceanSurroundsTheMap(ContinentMap m) {
        int n = m.grid().cells();
        for (int i = 0; i < n; i++) {
            for (int cell : new int[] {i, (n - 1) * n + i, i * n, i * n + n - 1}) {
                assertEquals(Terrain.OCEAN.ordinal(), m.grids().terrain()[cell]);
            }
        }
    }

    private static void regionsAreWhole(ContinentMap m) {
        assertTrue(m.regions().size() >= 40 && m.regions().size() <= 80, "regions " + m.regions().size());
        int[] cells = new int[m.regions().size()];
        for (byte b : m.grids().region()) {
            if ((b & 0xff) != ContinentMap.NO_REGION) {
                cells[b & 0xff]++;
            }
        }
        Set<String> names = new HashSet<>();
        for (Region r : m.regions()) {
            assertEquals(r.cells(), cells[r.id().value()]);
            assertTrue(names.add(r.name()), "duplicate region name " + r.name());
            assertFalse(r.resources().isEmpty());
            r.neighbours().forEach(o -> assertTrue(m.region(o).neighbours().contains(r.id()), "one-sided border"));
        }
    }

    private static void riversRunDownhill(ContinentMap m) {
        for (River r : m.rivers()) {
            double previous = Double.MAX_VALUE;
            for (River.Point p : r.points()) {
                assertTrue(p.surfaceY() <= previous + 1e-9, "river climbs from " + previous + " to " + p.surfaceY());
                previous = p.surfaceY();
            }
        }
    }

    private static void settlementsStandOnDryLand(ContinentMap m) {
        for (SettlementSite s : m.sites()) {
            assertFalse(m.terrainAt(s.x(), s.z()).isWater(), s.id() + " is under water");
            assertTrue(s.groundY() > 63, s.id() + " ground at " + s.groundY());
            assertTrue(m.regionAt(s.x(), s.z()).orElseThrow().id().equals(s.region()));
            assertEquals(SettlementType.TOWN, m.site(s.marketTown()).type());
            assertTrue(s.yields().size() >= 5, s.id() + " has almost nothing to live on");
            for (SettlementSite o : m.sites()) {
                if (!o.id().equals(s.id())) {
                    double d = Math.sqrt(Math.pow(o.x() - s.x(), 2) + Math.pow(o.z() - s.z(), 2));
                    assertTrue(d >= s.type().radius() + o.type().radius(), "settlements overlap: " + d);
                }
            }
        }
    }

    private static void roadsReachEverywhere(ContinentMap m) {
        for (Road r : m.roads()) {
            List<Road.Point> p = r.points();
            SettlementSite a = m.site(r.from());
            SettlementSite b = m.site(r.to());
            assertEquals(new Road.Point(a.x(), a.z()), p.get(0));
            assertEquals(new Road.Point(b.x(), b.z()), p.get(p.size() - 1));
            for (int i = 1; i < p.size(); i++) {
                assertTrue(Math.abs(p.get(i).x() - p.get(i - 1).x()) <= MapGrid.CELL
                        && Math.abs(p.get(i).z() - p.get(i - 1).z()) <= MapGrid.CELL, "gap in road");
                assertFalse(m.terrainAt(p.get(i).x(), p.get(i).z()).isWater(), "road under water");
            }
        }
        Set<SettlementId> seen = new HashSet<>(Set.of(new SettlementId(0)));
        ArrayDeque<SettlementId> todo = new ArrayDeque<>(seen);
        while (!todo.isEmpty()) {
            SettlementId s = todo.poll();
            for (Road r : m.roads()) {
                SettlementId other = r.from().equals(s) ? r.to() : r.to().equals(s) ? r.from() : null;
                if (other != null && seen.add(other)) {
                    todo.add(other);
                }
            }
        }
        assertEquals(m.sites().size(), seen.size(), "some settlements cannot be reached by road");
    }

    private static void placesAreSpread(ContinentMap m, StateView s) {
        long ruins = s.settlements().values().stream().filter(t -> t.ruined()).count();
        assertEquals(ruins, m.pointsOfInterest().stream().filter(p -> p.kind() == PointOfInterest.Kind.RUIN).count());
        for (PointOfInterest p : m.pointsOfInterest()) {
            assertFalse(m.terrainAt(p.x(), p.z()).isWater(), p + " is under water");
        }
        assertTrue(m.pointsOfInterest().size() >= 15, "only " + m.pointsOfInterest().size() + " places to find");
    }
}
