package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Genesis;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Properties of the block-level land that hold on every seed. */
class LandTest {
    private static final Map<Long, LandChunk> CACHE = new HashMap<>();
    private static LandModel cachedLand;

    /** M2 acceptance: the physical settlement stands within 8 blocks of its place on the strategic map. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void settlementsStandWhereTheMapSays(long seed) {
        LandModel land = Worlds.land(seed);
        assertEquals(land.map().sites().size(), land.plans().size());
        List<String> stray = new ArrayList<>();
        for (SitePlan plan : land.plans()) {
            SettlementSite site = plan.info().site();
            assertTrue(plan.pieces().size() >= 4, () -> plan.info().name() + " has only " + plan.pieces().size() + " buildings");
            boolean near = false;
            for (int dz = -8; dz <= 8; dz++) {
                for (int dx = -8; dx <= 8; dx++) {
                    Ground g = cover(land, site.x() + dx, site.z() + dz);
                    near |= dx * dx + dz * dz <= 64 && (g == Ground.PLAZA || g == Ground.BUILDING || g.isRoad());
                }
            }
            if (!near) {
                stray.add(plan.info().name() + " at " + site.x() + " " + site.z());
            }
        }
        assertEquals(List.of(), stray);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void buildingsNeitherOverlapNorStandInWater(long seed) {
        LandModel land = Worlds.land(seed);
        List<String> bad = new ArrayList<>();
        for (SitePlan plan : land.plans()) {
            Set<Long> taken = new HashSet<>();
            for (SitePlan.Piece p : plan.pieces()) {
                boolean clash = false;
                boolean wet = false;
                for (int x = p.x(); x <= p.maxX(); x++) {
                    for (int z = p.z(); z <= p.maxZ(); z++) {
                        clash |= !taken.add((long) x << 32 | z & 0xffffffffL);
                        wet |= chunk(land, x, z).water(column(x, z)) > p.y();
                    }
                }
                if (clash || wet) {
                    bad.add(plan.info().name() + ": " + p.blueprint().id() + (clash ? " overlaps" : " is flooded"));
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    /** Neither a road nor a slope beside it pulls the ground from under a house or heaps it up against the door. */
    @ParameterizedTest
    @ValueSource(longs = {1, 5, 7, 15, 18, 23})
    void everythingStandsOnItsOwnGround(long seed) {
        LandModel land = Worlds.land(seed);
        List<String> bad = new ArrayList<>();
        for (SitePlan plan : land.plans()) {
            for (SitePlan.Piece p : plan.pieces()) {
                int worst = 0;
                for (int x = p.x() - 1; x <= p.maxX() + 1; x++) {
                    for (int z = p.z() - 1; z <= p.maxZ() + 1; z++) {
                        LandChunk c = chunk(land, x, z);
                        int i = column(x, z);
                        if (c.water(i) == LandChunk.DRY) {
                            worst = Math.max(worst, Math.abs(c.ground(i) - p.y()));
                        }
                    }
                }
                if (worst > 1) {
                    bad.add(plan.info().name() + ": " + p.blueprint().id() + " at " + p.x() + " " + p.y() + " " + p.z() + " is " + worst + " off its ground");
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    /** Nobody opens their front door on a neighbour's wall. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void everyDoorOpensOnFreeGround(long seed) {
        List<String> bad = new ArrayList<>();
        for (SitePlan plan : Worlds.land(seed).plans()) {
            for (SitePlan.Piece p : plan.pieces()) {
                if (p.blueprint().function().equals("street")) {
                    continue; // Lamps and flower tubs have no door.
                }
                for (SitePlan.Piece q : plan.pieces()) {
                    if (p != q && p.doorX() >= q.x() && p.doorX() <= q.maxX() && p.doorZ() >= q.z() && p.doorZ() <= q.maxZ()) {
                        bad.add(plan.info().name() + ": " + p.blueprint().id() + " opens on " + q.blueprint().id());
                    }
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    /**
     * Lamps light the way through every town, castle and village, not only the main streets. Some of it stays dark, because
     * lamps stand at the edge and out of the way of doors: the middle of a wide yard is far from any.
     */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void streetsAreLitAtNight(long seed) {
        List<String> dark = new ArrayList<>();
        for (SitePlan plan : Worlds.land(seed).plans()) {
            List<SitePlan.Piece> lamps = plan.pieces().stream().filter(p -> p.blueprint().id().endsWith("town/lamp")).toList();
            int cx = plan.info().site().x();
            int cz = plan.info().site().z();
            int streets = 0;
            int lit = 0;
            for (int z = cz - 40; z <= cz + 40; z++) {
                for (int x = cx - 40; x <= cx + 40; x++) {
                    if (plan.coverAt(x, z).isRoad()) {
                        int bx = x;
                        int bz = z;
                        streets++;
                        lit += lamps.stream().anyMatch(l -> Math.abs(l.x() - bx) + Math.abs(l.z() - bz) <= 14) ? 1 : 0;
                    }
                }
            }
            if (lit < 0.75 * streets) {
                dark.add(plan.info().name() + " (" + plan.info().site().type() + "): " + 100 * lit / streets + "% of its streets");
            }
        }
        assertEquals(List.of(), dark);
    }

    /** In this world a castle finds no room for the plan it was given, which used to end the game before it had begun. */
    @Test
    void aCastleWithoutRoomGetsAnotherPlan() {
        Genesis g = Genesis.create(CampaignSettings.standard(11), GameContent.loadBundled());
        LandModel land = new LandModel(g.map(), g.state(), Blueprints.load("ostrane"), LandModel.LAYOUT);
        assertEquals(g.map().sites().size(), land.plans().size());
    }

    /** Minecraft builds chunks in any order and on many threads, so a chunk may depend on nothing but its position. */
    @Test
    void chunksDoNotDependOnTheOrderTheyAreAskedFor() {
        LandModel first = Worlds.land(2);
        LandModel second = Worlds.build(2);
        List<int[]> chunks = new ArrayList<>();
        Random random = new Random(7);
        for (int i = 0; i < 400; i++) {
            chunks.add(new int[] {random.nextInt(-256, 256), random.nextInt(-256, 256)});
        }
        for (SitePlan plan : first.plans()) {
            chunks.add(new int[] {plan.info().site().x() >> 4, plan.info().site().z() >> 4});
        }
        List<Integer> forward = chunks.stream().map(c -> print(first.chunk(c[0], c[1]))).toList();
        Collections.reverse(chunks);
        List<Integer> backward = new ArrayList<>(chunks.parallelStream().map(c -> print(second.chunk(c[0], c[1]))).toList());
        Collections.reverse(backward);
        assertEquals(forward, backward);
    }

    @Test
    void theContinentIsAnIsland() {
        LandModel land = Worlds.land(4);
        int edge = land.map().settings().size() / 2;
        for (int t = -edge; t < edge; t += 16) {
            for (int[] p : new int[][] {{t, -edge}, {t, edge - 1}, {-edge, t}, {edge - 1, t}, {t, 3 * edge}, {-5 * edge, t}}) {
                assertEquals(Terrain.OCEAN, land.terrainAt(p[0], p[1]));
                assertTrue(chunk(land, p[0], p[1]).ground(column(p[0], p[1])) < LandModel.SEA_LEVEL - 3);
            }
        }
    }

    /** Water that stands higher than the open air beside it would pour over the land as soon as a block is touched. */
    @Test
    void standingWaterIsContained() {
        LandModel land = Worlds.land(3);
        List<String> spills = new ArrayList<>();
        for (int cz = -160; cz < 160; cz += 3) {
            for (int cx = -160; cx < 160; cx += 3) {
                LandChunk c = land.chunk(cx, cz);
                for (int i = 0; i < 256; i++) {
                    int x = i & 15;
                    int z = i >> 4;
                    if (c.water(i) == LandChunk.DRY || c.river(i) || x == 15 || z == 15) {
                        continue;
                    }
                    for (int j : new int[] {i + 1, i + 16}) {
                        if (!c.river(j) && Math.max(c.ground(j), c.water(j)) < c.water(i)) {
                            spills.add((cx * 16 + x) + " " + c.water(i) + " " + (cz * 16 + z));
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), spills);
    }

    private static int print(LandChunk c) {
        int h = 0;
        for (int i = 0; i < 256; i++) {
            h = 31 * h + c.ground(i);
            h = 31 * h + c.water(i);
            h = 31 * h + c.deck(i);
            h = 31 * h + c.cover(i).ordinal();
            h = 31 * h + c.terrain(i).ordinal();
            h = 31 * h + c.slope(i);
            h = 31 * h + (c.step(i) ? 1 : 0) + (c.pier(i) ? 2 : 0) + (c.river(i) ? 4 : 0);
        }
        return h;
    }

    private static Ground cover(LandModel land, int x, int z) {
        return chunk(land, x, z).cover(column(x, z));
    }

    /** Remembers the last few hundred chunks, because the checks above ask block by block. */
    private static LandChunk chunk(LandModel land, int x, int z) {
        if (land != cachedLand || CACHE.size() > 500) {
            CACHE.clear();
            cachedLand = land;
        }
        return CACHE.computeIfAbsent((long) (x >> 4) << 32 | (z >> 4) & 0xffffffffL, k -> land.chunk(x >> 4, z >> 4));
    }

    private static int column(int x, int z) {
        return (z & 15) << 4 | x & 15;
    }
}
