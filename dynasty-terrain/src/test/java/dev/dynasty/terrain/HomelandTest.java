package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.GameContent;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.people.Folk;
import dev.dynasty.terrain.people.Resident;
import dev.dynasty.terrain.people.Stop;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The opening chapter must be playable on every continent. */
class HomelandTest {
    private static final GameContent CONTENT = GameContent.loadBundled();

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void everythingTheStoryNeedsLiesNearHome(long seed) {
        LandModel land = Worlds.land(seed);
        Homeland h = land.homeland();
        SettlementSite home = land.map().site(h.home());
        assertEquals(Homeland.CULTURE, land.plans().get(h.home().value()).info().culture());
        assertEquals(SettlementType.VILLAGE, home.type());
        assertEquals(SettlementType.TOWN, land.map().site(h.town()).type());
        assertEquals(SettlementType.CASTLE, land.map().site(h.castle()).type());
        assertEquals(PointOfInterest.Kind.BANDIT_HIDEOUT, land.map().pointsOfInterest().get(h.camp()).kind());
        assertTrue(h.camp() != h.den() && !h.home().equals(h.neighbour()));
        PointOfInterest camp = land.map().pointsOfInterest().get(h.camp());
        assertTrue(Math.hypot(camp.x() - home.x(), camp.z() - home.z()) < 1200, "the Rook is a morning's walk away");
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void theVaultStandsDryAndWhole(long seed) {
        LandModel land = Worlds.land(seed);
        Vault v = land.vault();
        SettlementSite home = land.map().site(land.homeland().home());
        double d = Math.hypot(v.x() - home.x(), v.z() - home.z());
        assertTrue(d >= 240 && d <= 540, () -> d + " blocks away");
        assertEquals(6, v.pieces().size());
        for (int i = -14; i <= 14; i += 2) {
            for (int k = -14; k <= 14; k += 2) {
                LandChunk c = land.chunk(v.x() + i >> 4, v.z() + k >> 4);
                int at = (v.z() + k & 15) << 4 | v.x() + i & 15;
                assertEquals(LandChunk.DRY, c.water(at));
                assertEquals(v.y(), c.ground(at));
            }
        }
        // Tiles meet without gap or overlap.
        long area = v.pieces().stream().mapToLong(p -> (long) (p.maxX() - p.x() + 1) * (p.maxZ() - p.z() + 1)).sum();
        int w = v.pieces().stream().mapToInt(SitePlan.Piece::maxX).max().orElseThrow() - v.pieces().stream().mapToInt(SitePlan.Piece::x).min().orElseThrow() + 1;
        int l = v.pieces().stream().mapToInt(SitePlan.Piece::maxZ).max().orElseThrow() - v.pieces().stream().mapToInt(SitePlan.Piece::z).min().orElseThrow() + 1;
        assertEquals(area, (long) w * l);
        assertEquals(12, v.spots("seal").size());
        assertEquals(4, v.spots("ward").size());
        // The door looks at the village and the bell hangs under the mound.
        Spot step = v.spot("step");
        assertTrue(Math.hypot(step.x() - home.x(), step.z() - home.z()) < d);
        assertEquals(v.y(), step.y());
        assertTrue(v.holds(v.spot("shard").x(), v.spot("shard").y(), v.spot("shard").z()));
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void everybodyHasABedAndADaysWork(long seed) {
        LandModel land = Worlds.land(seed);
        Homeland h = land.homeland();
        String sizes = folk(land, h.home().value()).size() + ", " + folk(land, h.town().value()).size() + ", " + folk(land, h.castle().value()).size();
        assertTrue(folk(land, h.home().value()).size() >= 12, sizes);
        assertTrue(folk(land, h.town().value()).size() >= 24, sizes);
        assertTrue(folk(land, h.castle().value()).size() >= 10, sizes);
        List<Resident> village = folk(land, h.home().value());
        assertEquals(1, village.stream().filter(r -> r.role().equals("reeve")).count());
        assertEquals(1, folk(land, h.town().value()).stream().filter(r -> r.role().equals("magister")).count());
        assertEquals(1, folk(land, h.castle().value()).stream().filter(r -> r.role().equals("lord")).count());
        long abed = village.stream().filter(r -> r.at(3, 120).rest() == Stop.Rest.LIE).count();
        long fields = village.stream().filter(r -> r.at(3, 600).clip().equals("work_field")).count();
        assertTrue(abed >= village.size() - 2, () -> abed + " asleep at two in the morning");
        assertTrue(fields >= 2, () -> fields + " in the fields at ten");
        // Two people never share a bed.
        assertEquals(village.size(), village.stream().map(r -> r.bed().spot()).distinct().count());
    }

    /** Contracts send the player to any of them, and somebody there has to pay. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 11})
    void everyPlaceHasSomebodyWhoPays(long seed) {
        LandModel land = Worlds.land(seed);
        List<String> without = new ArrayList<>();
        for (int i = 0; i < land.plans().size(); i++) {
            SitePlan plan = land.plans().get(i);
            if (!plan.info().ruined() && folk(land, i).stream().noneMatch(r -> List.of("reeve", "innkeeper", "captain").contains(r.role()))) {
                without.add(i + " " + plan.info().site().type() + " with " + plan.pieces().stream().map(p -> p.blueprint().id()).distinct().toList()
                        + " and " + folk(land, i).size() + " people");
            }
        }
        assertTrue(without.isEmpty(), () -> String.join("\n", without));
    }

    /** Those who may join the player, and what their stories need, each wait in a building of their own. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 11, 27, 58, 101})
    void companionsHaveAPlaceToWait(long seed) {
        LandModel land = Worlds.land(seed);
        SitePlan village = land.plans().get(land.homeland().home().value());
        SitePlan town = land.plans().get(land.homeland().town().value());
        for (String[] place : new String[][] {{"village/barn", "bench"}, {"longhouse", "floor"}, {"chapel", "relic"}, {"chapel", "seat"}}) {
            assertTrue(has(village, place[0], place[1]), () -> "the village has no " + String.join(" with a ", place));
        }
        for (String[] place : new String[][] {{"town/inn", "seat"}, {"town/guild_hall", "bench"}, {"town/church", "seat"}}) {
            assertTrue(has(town, place[0], place[1]), () -> "the town has no " + String.join(" with a ", place));
        }
    }

    private static boolean has(SitePlan plan, String building, String anchor) {
        return plan.pieces().stream().anyMatch(p -> p.blueprint().id().contains(building) && p.blueprint().anchors().stream().anyMatch(a -> a.kind().equals(anchor)));
    }

    /** Whoever stands on built-up ground stands where the building has a place for them, and not in its wall. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 33, 58})
    void nobodyStandsInAWall(long seed) {
        LandModel land = Worlds.land(seed);
        List<String> stuck = new ArrayList<>();
        for (SitePlan plan : land.plans()) {
            if (plan.info().ruined()) {
                continue;
            }
            Set<Spot> places = new HashSet<>();
            for (SitePlan.Piece p : plan.pieces()) {
                p.blueprint().anchors().forEach(a -> places.add(p.spot(a)));
            }
            plan.below().forEach(p -> p.blueprint().anchors().forEach(a -> places.add(p.spot(a))));
            for (Resident r : folk(land, plan.info().site().id().value())) {
                for (Stop s : Stream.concat(r.work().stream(), r.leisure().stream()).toList()) {
                    boolean gate = plan.pieces().stream().anyMatch(p -> p.blueprint().function().equals("gate") && s.spot().x() >= p.x()
                            && s.spot().x() <= p.maxX() && s.spot().z() >= p.z() && s.spot().z() <= p.maxZ());
                    if (plan.coverAt(s.spot().x(), s.spot().z()) == Ground.BUILDING && !gate && !places.contains(s.spot())) {
                        stuck.add(plan.info().name() + ": " + s);
                    }
                }
            }
        }
        assertEquals(List.of(), stuck);
    }

    /** Nobody shares a full name with anybody, and those who hand out work share not even the first. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5})
    void nobodyIsCalledTheSame(long seed) {
        LandModel land = Worlds.land(seed);
        Set<String> names = new HashSet<>();
        Set<String> payers = new HashSet<>();
        List<String> twice = new ArrayList<>();
        for (int i = 0; i < land.plans().size(); i++) {
            Set<String> given = new HashSet<>();
            for (Resident r : folk(land, i)) {
                String first = r.name().split(" ")[0];
                if (!names.add(r.name()) || !given.add(first) || List.of("reeve", "innkeeper", "captain").contains(r.role()) && !payers.add(first)) {
                    twice.add(r.name() + ", " + r.role() + " in " + land.plans().get(i).info().name());
                }
            }
        }
        assertEquals(List.of(), twice);
    }

    /** Guards of a moated castle once had their posts in the moat, where they floated. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 11, 27, 33, 58, 101})
    void nobodyStandsInWater(long seed) {
        LandModel land = Worlds.land(seed);
        List<String> wet = new ArrayList<>();
        for (SitePlan plan : land.plans()) {
            if (plan.info().ruined()) {
                continue;
            }
            for (Resident r : folk(land, plan.info().site().id().value())) {
                for (Stop s : Stream.of(r.work().stream(), r.leisure().stream(), Stream.of(r.bed(), r.hearth())).flatMap(t -> t).toList()) {
                    int x = s.spot().x();
                    int z = s.spot().z();
                    if (land.chunk(x >> 4, z >> 4).water((z & 15) << 4 | x & 15) != LandChunk.DRY) {
                        wet.add(plan.info().site().type() + " " + plan.info().name() + ": " + r.role() + " " + r.slot() + " at " + s);
                    }
                }
            }
        }
        assertEquals(List.of(), wet, () -> wet.size() + " stand in water:\n" + String.join("\n", wet));
    }

    @Test
    void aSettlementsPeopleNeverChange() {
        LandModel land = Worlds.land(1);
        assertEquals(folk(land, land.homeland().town().value()), folk(land, land.homeland().town().value()));
    }

    private static List<Resident> folk(LandModel land, int site) {
        SitePlan plan = land.plans().get(site);
        return Folk.of(plan, CONTENT.culture(plan.info().culture()), (x, z) -> land.chunk(x >> 4, z >> 4).ground((z & 15) << 4 | x & 15),
                new RandomStreams(land.map().settings().seed()));
    }
}
