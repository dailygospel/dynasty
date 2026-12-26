package dev.dynasty.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What lies under settlements, and the lamps that light the way there. */
class UndercroftTest {
    private static List<SitePlan> living(LandModel land) {
        return land.plans().stream().filter(p -> !p.info().ruined()).toList();
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 5})
    void everyPlaceOfTodayHasOne(long seed) {
        List<SitePlan> plans = living(Worlds.land(seed));
        for (SitePlan p : plans) {
            if (p.info().site().type() == SettlementType.CASTLE) {
                assertTrue(p.below("undercroft").isPresent(), "nothing under the castle of " + p.info().name());
                assertEquals(1, p.below().stream().filter(q -> q.blueprint().id().endsWith("drain_mouth")).count(), p.info().name());
            }
        }
        long gaols = plans.stream().filter(p -> p.below("gaol").isPresent()).count();
        long others = plans.stream().filter(p -> p.info().site().type() != SettlementType.CASTLE).count();
        // Here and there a village by a river has not enough dry ground. Its thieves are taken to the neighbours.
        assertTrue(gaols >= others - 1, gaols + " gaols in " + others + " places");
    }

    /** Campaigns that began with an earlier edition get as much as there is room for. */
    @ParameterizedTest
    @CsvSource({"1, 1, 1", "1, 2, 1", "1, 3, 0.8", "1, 4, 0.5", "3, 3, 0.8", "3, 4, 0.5"})
    void olderPlacesHaveRoomAsWell(long seed, int layout, double share) {
        List<SitePlan> castles = living(Worlds.build(seed, layout)).stream().filter(p -> p.info().site().type() == SettlementType.CASTLE).toList();
        long with = castles.stream().filter(p -> p.below("undercroft").isPresent()).count();
        assertTrue(with >= share * castles.size(), with + " of " + castles.size());
    }

    /** Turrets and boulders stand on free ground, and the vault keeps below every footing. */
    @ParameterizedTest
    @ValueSource(longs = {1, 3, 5})
    void nothingAboveIsInTheWay(long seed) {
        for (SitePlan p : living(Worlds.land(seed))) {
            int ground = p.info().site().groundY();
            for (SitePlan.Piece q : p.below()) {
                int top = q.y() - q.blueprint().sink() + q.blueprint().height();
                if (q.blueprint().function().equals("gaol") || top <= ground - 4) {
                    continue;
                }
                for (SitePlan.Piece r : p.pieces()) {
                    assertTrue(q.maxX() < r.x() || r.maxX() < q.x() || q.maxZ() < r.z() || r.maxZ() < q.z(), q.blueprint().id() + " meets " + r.blueprint().id() + " in " + p.info().name());
                }
            }
        }
    }

    /** Whoever rides through a gate rides past the lamps and not into one. */
    @ParameterizedTest
    @CsvSource({"1, 5", "2, 5", "3, 5", "5, 5", "1, 3", "3, 4"})
    void noLampStandsInAGateway(long seed, int layout) {
        int misplaced = 0;
        for (SitePlan p : living(layout == LandModel.LAYOUT ? Worlds.land(seed) : Worlds.build(seed, layout))) {
            misplaced += p.misplaced().size();
            for (SitePlan.Piece gate : p.pieces()) {
                if (gate.blueprint().function().equals("gate")) {
                    for (SitePlan.Piece lamp : p.pieces()) {
                        int[] to = GroundPlan.unspin(lamp.x() - gate.doorX(), lamp.z() - gate.doorZ(), gate.turns());
                        assertTrue(!lamp.blueprint().id().endsWith("lamp") || Math.abs(to[0]) > 2 || Math.abs(to[1]) > 26,
                                "a lamp " + to[0] + " beside and " + to[1] + " before a gate of " + p.info().name());
                    }
                }
            }
        }
        assertTrue(misplaced > 0, "nothing was ever wrong");
    }
}
