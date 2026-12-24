package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** M2 acceptance: every settlement can be reached from its neighbours on foot, by road, without a jump above one block. */
class RoadWalkTest {
    private static final int CORRIDOR = 3;

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 15})
    void everyRoadCanBeWalked(long seed) {
        LandModel land = Worlds.land(seed);
        Walker w = new Walker(land);
        List<String> blocked = new ArrayList<>();
        for (Road r : land.map().roads()) {
            if (!w.walk(r)) {
                blocked.add(r.from() + " to " + r.to() + ", reached " + w.closest);
            }
        }
        assertEquals(List.of(), blocked, "blocked roads on seed " + seed);
    }

    private static final class Walker {
        private final LandModel land;
        private final Map<Long, LandChunk> chunks = new HashMap<>();
        private String closest;

        Walker(LandModel land) {
            this.land = land;
        }

        boolean walk(Road road) {
            Set<Long> corridor = new HashSet<>();
            for (Road.Point p : road.points()) {
                for (int dz = -CORRIDOR; dz <= CORRIDOR; dz++) {
                    for (int dx = -CORRIDOR; dx <= CORRIDOR; dx++) {
                        corridor.add(key(Math.floorDiv(p.x(), 16) + dx, Math.floorDiv(p.z(), 16) + dz));
                    }
                }
            }
            for (SitePlan s : land.plans()) {
                // A road that meets a town goes on through its streets, however it runs on the map.
                SettlementSite site = s.info().site();
                if (road.points().stream().anyMatch(p -> Math.hypot(p.x() - site.x(), p.z() - site.z()) < 128)) {
                    for (int dz = -8; dz <= 8; dz++) {
                        for (int dx = -8; dx <= 8; dx++) {
                            corridor.add(key(Math.floorDiv(site.x(), 16) + dx, Math.floorDiv(site.z(), 16) + dz));
                        }
                    }
                }
            }
            SettlementSite from = land.map().site(road.from());
            SettlementSite to = land.map().site(road.to());
            ArrayDeque<long[]> queue = new ArrayDeque<>();
            Set<Long> seen = new HashSet<>();
            for (int d = 0; d < 9 && queue.isEmpty(); d++) {
                for (int dz = -d; dz <= d; dz++) {
                    for (int dx = -d; dx <= d; dx++) {
                        if (road(from.x() + dx, from.z() + dz) && seen.add(key(from.x() + dx, from.z() + dz))) {
                            queue.add(new long[] {from.x() + dx, from.z() + dz});
                        }
                    }
                }
            }
            double best = 1e9;
            while (!queue.isEmpty()) {
                long[] c = queue.poll();
                int x = (int) c[0];
                int z = (int) c[1];
                double left = Math.hypot(x - to.x(), z - to.z());
                if (left < 8) {
                    return true;
                }
                if (left < best) {
                    best = left;
                    closest = x + " " + walk(x, z) + " " + z;
                }
                for (int k = 0; k < 4; k++) {
                    int nx = x + SiteFrame.DX[k];
                    int nz = z + SiteFrame.DZ[k];
                    if (corridor.contains(key(Math.floorDiv(nx, 16), Math.floorDiv(nz, 16))) && road(nx, nz)
                            && Math.abs(walk(nx, nz) - walk(x, z)) <= 1 && seen.add(key(nx, nz))) {
                        queue.add(new long[] {nx, nz});
                    }
                }
            }
            return false;
        }

        private LandChunk chunk(int x, int z) {
            return chunks.computeIfAbsent(key(Math.floorDiv(x, 16), Math.floorDiv(z, 16)),
                    k -> land.chunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16)));
        }

        private boolean road(int x, int z) {
            return chunk(x, z).cover(Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16)).isRoad();
        }

        private int walk(int x, int z) {
            return chunk(x, z).walk(Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16));
        }

        private static long key(int x, int z) {
            return (long) x << 32 | z & 0xffffffffL;
        }
    }
}
