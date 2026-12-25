package dev.dynasty.mod.war;

import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.combat.battle.Works;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.SiegeEngine;
import dev.dynasty.mod.gametest.ContinentGameTests;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Curtain;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Sieges of places as they stand in the world. The rules of an assault are tested without it, in {@code dynasty-combat}. */
public final class SiegeGameTests {
    private static final int PATIENCE = 60_000;
    /** Blocks around a gate that have to be awake. */
    private static final int REACH = 72;

    /** The walled places of a type, those nearest to the middle of the continent first. */
    private static List<SettlementId> walled(SettlementType type, boolean weak) {
        Campaign c = CampaignManager.campaign();
        return c.sim().map().sites().stream().filter(s -> s.type() == type).sorted(Comparator.comparingDouble(s -> Math.hypot(s.x(), s.z()))).map(SettlementSite::id)
                .filter(id -> Leaguer.curtain(c, id) != null && !(weak && Double.isNaN(Leaguer.curtain(c, id).weak()))).toList();
    }

    private static void awake(ServerLevel level, Curtain k, boolean on) {
        for (int x = (int) k.x() - REACH >> 4; x <= (int) k.x() + REACH >> 4; x++) {
            for (int z = (int) k.z() - REACH >> 4; z <= (int) k.z() + REACH >> 4; z++) {
                level.setChunkForced(x, z, on);
                if (on) {
                    level.getChunk(x, z);
                }
            }
        }
    }

    private static Map<BlockPos, BlockState> around(ServerLevel level, Curtain k) {
        Map<BlockPos, BlockState> all = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed((int) k.x() - 40, k.base() - 8, (int) k.z() - 40, (int) k.x() + 40, k.base() + 24, (int) k.z() + 40)) {
            all.put(p.immutable(), level.getBlockState(p));
        }
        return all;
    }

    /** A gate shuts and gives way, a wall comes down far enough to walk through it, and masons leave everything as it was. */
    @GameTest(maxTicks = 4000)
    public void wallsFallAndAreMended(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        for (SettlementId at : List.of(walled(SettlementType.CASTLE, true).get(1), walled(SettlementType.TOWN, true).get(1))) {
            Curtain k = Leaguer.curtain(c, at);
            awake(level, k, true);
            Masonry m = new Masonry(level, k);
            // Bars and railings reach for their neighbours when their chunk wakes, which may be before this or during it.
            around(level, k).forEach((p, state) -> {
                if (state.getBlock() instanceof CrossCollisionBlock) {
                    level.setBlock(p, Block.updateFromNeighbourShapes(state, level, p), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            });
            Map<BlockPos, BlockState> before = around(level, k);
            String name = c.settlement(at).name();
            helper.assertTrue(!m.isShut() && !m.isBreached(), name + " is broken from the start");
            m.shut();
            helper.assertTrue(m.isShut(), "the gate of " + name + " does not shut");
            for (int u = -(int) k.passage(); u <= (int) k.passage(); u++) {
                for (int y = 0; y < 2; y++) {
                    BlockPos p = m.at(u, 2 - k.out(), y);
                    helper.assertTrue(!level.getBlockState(p).getCollisionShape(level, p).isEmpty(), "one can walk through the shut gate of " + name + " at " + u);
                }
            }
            m.hew(0.5);
            helper.assertTrue(m.isShut(), "half a gate is none in " + name);
            m.hew(0);
            helper.assertTrue(!m.isShut(), "the gate of " + name + " does not give way");
            int half = m.batter(0.5).size();
            int rest = m.batter(1).size();
            helper.assertTrue(half > 20 && rest > 20 && m.isBreached(), "of " + name + " fell " + half + " and " + rest);
            for (int v = -2; v < k.thick() + 2; v++) {
                BlockPos p = m.at((int) Math.round(k.weak()), v, 0);
                helper.assertTrue(level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty(), "rubble blocks the breach of " + name + " at " + v);
            }
            m.batter(0);
            Map<BlockPos, BlockState> after = around(level, k);
            // Snow on the parapet melts.
            List<String> odd = before.entrySet().stream().filter(e -> e.getValue().isSolid() && after.get(e.getKey()) != e.getValue()).map(e -> e.getKey().toShortString() + " " + e.getValue() + " is " + after.get(e.getKey())).toList();
            helper.assertTrue(odd.isEmpty(), odd.size() + " blocks of " + name + " are not as they were: " + odd.stream().limit(5).toList());
            awake(level, k, false);
        }
        helper.succeed();
    }

    /** A castle is stormed over ladders and through its gate. */
    @GameTest(maxTicks = PATIENCE, environment = "dynasty-gametest:storm")
    public void aCastleIsStormed(GameTestHelper helper) {
        storm(helper, walled(SettlementType.CASTLE, false).get(0), 100, 40, false);
    }

    /** A town is stormed. */
    @GameTest(maxTicks = PATIENCE, environment = "dynasty-gametest:storm")
    public void aTownIsStormed(GameTestHelper helper) {
        storm(helper, walled(SettlementType.TOWN, false).get(0), 100, 40, false);
    }

    /** A castle is stormed through a hole in its wall. */
    @GameTest(maxTicks = PATIENCE, environment = "dynasty-gametest:storm")
    public void aBreachIsStormed(GameTestHelper helper) {
        storm(helper, walled(SettlementType.CASTLE, true).get(2), 80, 40, true);
    }

    private static void storm(GameTestHelper helper, SettlementId at, int many, int few, boolean breached) {
        Campaign c = CampaignManager.campaign();
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Curtain k = Leaguer.curtain(c, at);
        String name = c.settlement(at).name();
        awake(level, k, true);
        Masonry m = new Masonry(level, k);
        FieldBattle b = Battles.storm(level, -1, m, breached, true, new Muster("those before it", "vaelmark", "vaelmark", 8, 0.5, WarCommands.allArms(many), List.of()),
                new Muster("those within", "ostrane", "ostrane", 8, 0.5, WarCommands.allArms(few), List.of()));
        int[] passed = new int[1];
        int[] most = new int[3];
        BiConsumer<String, FieldBattle> tell = (what, f) -> {
            Works w = f.field().works();
            DynastyMod.LOG.info("{} {} at {} s: fallen {} and {}; on the wall {}, inside {}; {}", name, what, f.field().time() / 20, f.fallen(0), f.fallen(1), most[1], most[2],
                    w.engines().stream().map(e -> "%s %.0f %.1f %s".formatted(e.kind(), e.u(), e.v(), e.way().open() ? "open" : "")).collect(Collectors.joining(", ")));
        };
        helper.onEachTick(() -> {
            if (b.isReady() && b.stage() == FieldBattle.Stage.FORMING && ++passed[0] > 60) {
                tell.accept("begins", b);
                b.sound();
            }
            if (b.stage() == FieldBattle.Stage.FIGHTING) {
                int up = 0;
                int in = 0;
                for (Map.Entry<Soldier, HumanoidNpc> e : b.bodies().entrySet()) {
                    Vec3 p = e.getValue().position();
                    double v = k.v(p.x, p.z);
                    if (e.getKey().side() == 0 && e.getKey().up()) {
                        up += v > 0 && v < k.thick() + 1 && p.y > k.base() + k.high() - 1 ? 1 : 0;
                        in += v > k.thick() + 1 && Math.abs(k.u(p.x, p.z)) < 60 ? 1 : 0;
                    }
                }
                most[1] = Math.max(most[1], up);
                most[2] = Math.max(most[2], in);
                if (b.field().time() % 400 == 0) {
                    tell.accept("fights", b);
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(b.stage() == FieldBattle.Stage.OVER, "they still fight over " + name))
                .thenExecute(() -> {
                    tell.accept("is over, won by " + b.field().winner(), b);
                    int winner = b.field().winner();
                    Battles.drop(b);
                    helper.assertTrue(winner >= 0, "nobody won " + name);
                    // Those within may give up early once the wall is lost, but not before there has been a fight on it.
                    helper.assertTrue(b.fallen(0) + b.fallen(1) > 3 && b.field().time() > 800, "they ran without a fight from " + name);
                    helper.assertTrue(most[1] + most[2] > 0, "nobody got into " + name + " or onto its walls");
                    AABB all = new AABB(k.x() - 70, k.base() - 20, k.z() - 70, k.x() + 70, k.base() + 60, k.z() + 70);
                    helper.assertTrue(level.getEntitiesOfClass(SiegeEngine.class, all).isEmpty(), "engines were left behind before " + name);
                    helper.assertTrue(around(level, k).values().stream().noneMatch(s -> s.is(DynastyBlocks.RUNGS)), "somebody left a hold on the walls of " + name);
                    awake(level, k, false);
                })
                .thenSucceed();
    }
}
