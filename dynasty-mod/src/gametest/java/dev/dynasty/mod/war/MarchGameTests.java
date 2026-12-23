package dev.dynasty.mod.war;

import dev.dynasty.combat.battle.Force;
import dev.dynasty.combat.battle.Group;
import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.content.TroopKind;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.war.Roster;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Whether hosts get where they are sent, over real country. A march is sent elsewhere with {@code -Ddynasty.march.seed}. */
public final class MarchGameTests {
    /** Blocks everybody has to go. */
    private static final double FAR = 80;
    /** Share that may be late: somebody always finds the one hollow tree. */
    private static final double LATE = 0.04;

    /** Both sides change places, across fields, woods, roads and the edges of villages. */
    @GameTest(maxTicks = 40_000, environment = "dynasty-gametest:march")
    public void everybodyGetsThere(GameTestHelper helper) {
        march(helper, false, 6, 5, LATE);
    }

    /** Straight through the middle of towns, where many are sent into a wall: they end up near it and leave it at that. */
    @GameTest(maxTicks = 40_000, environment = "dynasty-gametest:streets")
    public void hostsFindTheirWayThroughTowns(GameTestHelper helper) {
        march(helper, true, 4, 16, 0.15);
    }

    /**
     * Two hosts of twenty change places.
     *
     * @param towns whether they do so in the middle of settlements
     * @param places how many battlefields
     * @param near blocks from their place at which somebody has not arrived
     * @param allowed share who may not arrive
     */
    private static void march(GameTestHelper helper, boolean towns, int places, double near, double allowed) {
        ServerLevel level = helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dynasty-gametest", "continent")));
        SplittableRandom random = new SplittableRandom(Integer.getInteger("dynasty.march.seed", 7));
        List<FieldBattle> all = new ArrayList<>();
        Map<FieldBattle, String> names = new HashMap<>();
        List<ChunkPos> forced = new ArrayList<>();
        int most = Integer.getInteger("dynasty.march.places", places);
        List<SitePlan> plans = LiveLand.model().plans();
        for (int tries = 0; all.size() < most && tries < 400; tries++) {
            SitePlan plan = plans.get(tries % plans.size());
            SettlementSite s = plan.info().site();
            double a = random.nextDouble() * Math.PI * 2;
            double r = towns ? random.nextDouble() * plan.reach() * 0.6 : plan.reach() + 20 + random.nextInt(90);
            int x = (int) (s.x() + Math.cos(a) * r);
            int z = (int) (s.z() + Math.sin(a) * r);
            double b = random.nextDouble() * Math.PI * 2;
            boolean dry = true;
            for (int i = -60; i <= 60 && dry; i += 6) {
                for (int k = -18; k <= 18; k += 6) {
                    dry &= !LiveLand.model().map().terrainAt((int) (x + Math.cos(b) * i - Math.sin(b) * k), (int) (z + Math.sin(b) * i + Math.cos(b) * k)).isWater();
                }
            }
            if (!dry) {
                continue;
            }
            for (int i = -8; i <= 8; i++) {
                for (int k = -8; k <= 8; k++) {
                    level.getChunk((x >> 4) + i, (z >> 4) + k);
                }
            }
            // Without anybody who plays a level falls asleep, unless somebody insists.
            level.setChunkForced(x >> 4, z >> 4, true);
            forced.add(new ChunkPos(x >> 4, z >> 4));
            BlockPos at = new BlockPos(x, 0, z);
            FieldBattle f = Battles.begin(level, -1, at, Math.cos(b), Math.sin(b), army("ostrane"), army("grael"));
            all.add(f);
            names.put(f, plan.info().name() + " " + x + " " + z + " towards " + Math.round(Math.toDegrees(b)));
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(all.stream().allMatch(FieldBattle::isReady), "not everybody is there"))
                .thenExecute(() -> {
                    for (FieldBattle b : all) {
                        for (int side = 0; side < 2; side++) {
                            Force f = b.field().force(side);
                            for (Group g : f.groups()) {
                                double x = g.members().stream().mapToDouble(Soldier::x).average().orElse(0);
                                double z = g.members().stream().mapToDouble(Soldier::z).average().orElse(0);
                                g.command(true);
                                g.hold(x + f.faceX() * FAR, z + f.faceZ() * FAR, f.faceX(), f.faceZ());
                            }
                        }
                    }
                })
                .thenExecuteAfter(1500, () -> {
                    int late = 0;
                    int people = 0;
                    for (FieldBattle b : all) {
                        for (Map.Entry<Soldier, HumanoidNpc> e : b.bodies().entrySet()) {
                            Soldier s = e.getKey();
                            people++;
                            double left = Math.hypot(s.group().placeX(s) - s.x(), s.group().placeZ(s) - s.z());
                            if (left > near) {
                                late++;
                                DynastyMod.LOG.info("{}: {} is {} blocks short at {}", names.get(b), e.getValue().role().id(), Math.round(left), e.getValue().blockPosition().toShortString());
                            }
                        }
                    }
                    DynastyMod.LOG.info("{} of {} did not get where they were sent", late, people);
                    all.forEach(Battles::drop);
                    forced.forEach(c -> level.setChunkForced(c.x(), c.z(), false));
                    int fallen = all.stream().mapToInt(b -> b.fallen(0) + b.fallen(1)).sum();
                    // The hosts ride through each other, and now and then a horse goes over somebody. Nobody should suffocate or drown.
                    helper.assertTrue(people + fallen >= 40 * all.size() && fallen <= people / 50, people + " were there, and " + fallen + " fell");
                    helper.assertTrue(late <= people * allowed, late + " of " + people + " did not get where they were sent");
                })
                .thenSucceed();
    }

    private static Muster army(String culture) {
        return new Muster(culture, culture, culture, 8, 0.5, new Roster(Map.of(TroopKind.FOOTMAN, 10, TroopKind.BOWMAN, 3, TroopKind.RIDER, 4, TroopKind.LANCER, 3)), List.of());
    }
}
