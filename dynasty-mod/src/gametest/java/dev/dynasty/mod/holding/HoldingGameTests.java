package dev.dynasty.mod.holding;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.gametest.ContinentGameTests;
import dev.dynasty.strategy.holding.Boon;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.holding.BuildingType;
import dev.dynasty.strategy.holding.Survey;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Fiefs;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.HoldingCommand;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Look;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Buildings that builders and players put up in a holding, block by block. */
public final class HoldingGameTests {
    private static final int SKY = 240;

    /** Whatever builders put up is, by the surveyor's own measure, what it was sold as; and taking it apart yields less than it cost. */
    @GameTest(maxTicks = 4000)
    public void everyBlueprintIsWhatItIsSoldAs(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Campaign c = CampaignManager.campaign();
        List<String> wrong = new ArrayList<>();
        for (BuildingType t : c.sim().stewardship().rules().buildings().values()) {
            for (SettlementType s : SettlementType.values()) {
                t.plans(s).forEach((plan, size) -> {
                    Look look = c.land().plans().stream().filter(p -> p.info().site().type() == s).skip(1).findFirst().orElseThrow().look();
                    Draft d = Draft.of(c.server(), plan, 1, look);
                    int logs = 0;
                    int planks = 0;
                    int stone = 0;
                    for (Draft.Laid l : d.blocks()) {
                        level.setBlock(l.at().offset(0, SKY, 0), l.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        logs += l.state().is(BlockTags.LOGS) ? 1 : 0;
                        planks += l.state().is(BlockTags.PLANKS) ? 1 : 0;
                        stone += l.state().is(Blocks.COBBLESTONE) || l.state().is(Blocks.STONE) || l.state().is(Blocks.ANDESITE) || l.state().is(Blocks.GRANITE) || l.state().is(Blocks.DIORITE) ? 1 : 0;
                    }
                    Box box = d.box(0, SKY + d.plan().sink(), 0);
                    Map<String, Integer> lacks = Survey.of(box, Fittings.of(level)).missing(t);
                    if (!lacks.isEmpty()) {
                        wrong.add(plan + " is no " + t.id() + ", it lacks " + lacks);
                    }
                    if (logs / 16 + planks / 64 > Math.ceil(t.goods().getOrDefault("timber", 0) * size) || stone / 32 > Math.ceil(t.goods().getOrDefault("stone", 0) * size)) {
                        wrong.add(plan + " yields more than it costs: " + logs + " logs, " + planks + " planks, " + stone + " stones");
                    }
                    for (Draft.Laid l : d.blocks()) {
                        level.setBlock(l.at().offset(0, SKY, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                    }
                });
            }
        }
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    /** In places of every kind there is room for whatever can be built there. */
    @GameTest(maxTicks = 6000)
    public void thereIsRoomToBuild(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Campaign c = CampaignManager.campaign();
        List<String> wrong = new ArrayList<>();
        for (SettlementType s : SettlementType.values()) {
            SitePlan plan = c.land().plans().stream().filter(p -> p.info().site().type() == s && !p.info().ruined()).skip(1).findFirst().orElseThrow();
            for (BuildingType t : c.sim().stewardship().rules().buildings().values()) {
                if (t.most(s) > 0 && t.plans(s).keySet().stream().noneMatch(p -> plot(c, level, plan, t, p).isPresent())) {
                    wrong.add("no room for a " + t.id() + " in " + plan.info().name() + ", a " + s);
                }
            }
        }
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    /** A smithy put up by builders and one built by hand both count, stop counting without their anvil, and count again with a new one. */
    @GameTest(maxTicks = 6000)
    public void bothKindsOfSmithyCountAsLongAsTheyHaveAnAnvil(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Campaign c = CampaignManager.campaign();
        BuildingType smithy = c.sim().stewardship().rules().building("smithy").orElseThrow();
        SettlementId first = take(helper, c, SettlementType.VILLAGE);
        SettlementId second = take(helper, c, SettlementType.VILLAGE);

        // By builders: they take the hours they said they would, and lay every block.
        Plots.Verdict v = plot(c, level, c.plan(first), smithy, "village/smithy").orElseThrow(() -> new IllegalStateException("no room in " + first));
        helper.assertTrue(craft(c, first) == 0, "nothing stands there yet");
        helper.assertTrue(c.sim().apply(new HoldingCommand.Raise(first, "smithy", "village/smithy", v.box(), 0, 4)).accepted(), "builders do not come");
        int id = only(c, first).id();
        Builders.tick(c, level, 0);
        int begun = only(c, first).laid();
        c.sim().advance(only(c, first).hours() / 2);
        build(c, level);
        int half = only(c, first).laid();
        int all = Builders.draft(c, first, only(c, first)).blocks().size();
        helper.assertTrue(begun < half && half > all / 3 && half < all * 2 / 3, "after half the time " + half + " of " + all + " blocks are laid");
        c.sim().advance(only(c, first).hours());
        build(c, level);
        helper.assertTrue(only(c, first).stands() && only(c, first).laid() == all, "it is not finished: " + only(c, first));
        look(c, level, v.box());
        checks(helper, c, level, first, id);

        // By hand: four walls, a roof, and what a smith needs.
        Plots.Verdict w = plot(c, level, c.plan(second), smithy, "village/smithy").orElseThrow(() -> new IllegalStateException("no room in " + second));
        Box b = new Box(w.box().x0(), w.box().y0() + 1, w.box().z0(), w.box().x0() + 7, w.box().y0() + 5, w.box().z0() + 7);
        hut(level, b);
        BlockPos a = new BlockPos(b.x0(), b.y0(), b.z0());
        BlockPos z = new BlockPos(b.x1(), b.y0(), b.z1());
        Plots.Verdict marked = Plots.mark(c, level, c.plan(second), "smithy", a, z);
        helper.assertTrue(marked.no().isEmpty(), "it cannot be entered: " + marked.no());
        Map<String, Integer> lacks = Survey.of(marked.box(), Fittings.of(level)).missing(smithy);
        helper.assertTrue(lacks.keySet().equals(Set.of("anvil", "furnace")), "an empty hut lacks " + lacks);
        level.setBlock(a.offset(2, 1, 2), Blocks.ANVIL.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(a.offset(4, 1, 2), Blocks.FURNACE.defaultBlockState(), Block.UPDATE_ALL);
        helper.assertTrue(Survey.of(marked.box(), Fittings.of(level)).missing(smithy).isEmpty(), "a hut with an anvil and a furnace is a smithy");
        helper.assertTrue(craft(c, second) == 0, "nobody has entered it yet");
        helper.assertTrue(c.sim().apply(new HoldingCommand.Register(second, "smithy", marked.box())).accepted(), "it is not entered");
        checks(helper, c, level, second, only(c, second).id());
        helper.succeed();
    }

    private static void checks(GameTestHelper helper, Campaign c, ServerLevel level, SettlementId at, int id) {
        String name = c.settlement(at).name();
        Box box = only(c, at).box();
        helper.assertTrue(craft(c, at) > 0, "the smithy of " + name + " changes nothing");
        BlockPos anvil = BlockPos.betweenClosedStream(box.x0(), box.y0(), box.z0(), box.x1(), box.y1(), box.z1())
                .filter(p -> Fittings.kind(level.getBlockState(p)).equals("anvil")).map(BlockPos::immutable).findFirst().orElseThrow();
        BlockState was = level.getBlockState(anvil);
        level.setBlock(anvil, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        Inspector.touched(c, anvil);
        Inspector.tick(c, level, c.server().getTickCount() + 1);
        helper.assertTrue(only(c, at).stands(), "nobody looks before the dust has settled");
        look(c, level, box);
        helper.assertTrue(only(c, at).state() == Building.State.BROKEN && craft(c, at) == 0, "without an anvil it still counts in " + name);
        helper.assertTrue(Inspector.lacking(new Builders.Key(at, id)).equals(Map.of("anvil", 1)), "the books say it lacks " + Inspector.lacking(new Builders.Key(at, id)));
        level.setBlock(anvil, was, Block.UPDATE_ALL);
        Inspector.touched(c, anvil);
        look(c, level, box);
        helper.assertTrue(only(c, at).stands() && craft(c, at) > 0, "with a new anvil it does not count again in " + name);
    }

    // ---- helpers

    private static void look(Campaign c, ServerLevel level, Box box) {
        Inspector.touched(c, new BlockPos(box.x0(), box.y0() + 1, box.z0()));
        Inspector.tick(c, level, c.server().getTickCount() + Inspector.DEBOUNCE + 1);
    }

    private static void build(Campaign c, ServerLevel level) {
        for (int i = 1; i < 400; i++) {
            Builders.tick(c, level, i);
        }
    }

    private static double craft(Campaign c, SettlementId at) {
        return c.sim().stewardship().boons(c.sim().state(), at).get(Boon.CRAFT);
    }

    private static Building only(Campaign c, SettlementId at) {
        return c.sim().state().estates().get(at).buildings().getFirst();
    }

    /** Makes somebody the holder of a place. */
    private static SettlementId take(GameTestHelper helper, Campaign c, SettlementType type) {
        for (Kingdom k : c.sim().state().standingKingdoms()) {
            Optional<Settlement> s = type == SettlementType.VILLAGE ? Fiefs.village(c.sim().state(), c.sim().map(), k.id(), k.capital(), k.capital())
                    : Fiefs.seat(c.sim().state(), c.sim().map(), k.id(), type, k.capital(), Set.of());
            if (s.isPresent()) {
                helper.assertTrue(c.sim().apply(new StrategicCommand.SwearFealty("Aldric", false, "Harrow", DynastyId.parse("dynasty:ostrane"), k.id())).accepted(), "no oath");
                Clan own = c.sim().state().clans().get(c.sim().state().clans().lastKey());
                helper.assertTrue(c.sim().apply(new StrategicCommand.GrantFief(s.get().id(), own.id())).accepted(), "no fief");
                helper.assertTrue(c.sim().apply(new StrategicCommand.FillChest(own.id(), 5_000_000)).accepted(), "no coin");
                return s.get().id();
            }
        }
        throw new IllegalStateException("nobody has a " + type + " to spare");
    }

    /** The first plot that will do, from the middle outwards. */
    private static Optional<Plots.Verdict> plot(Campaign c, ServerLevel level, SitePlan plan, BuildingType t, String name) {
        Draft d = Draft.of(c.server(), name, 0, plan.look());
        int cx = plan.info().site().x();
        int cz = plan.info().site().z();
        int reach = plan.reach() + 16;
        for (int r = 0; r <= reach; r += 3) {
            for (int dx = -r; dx <= r; dx += 3) {
                for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 3 : Math.max(3, 2 * r)) {
                    int x = cx + dx;
                    int z = cz + dz;
                    if (Plots.owned(c, plan, t.id(), d, x, z)) {
                        for (int i = x - 16; i <= x + 40; i += 8) {
                            for (int j = z - 16; j <= z + 40; j += 8) {
                                level.getChunk(i >> 4, j >> 4);
                            }
                        }
                        Plots.Verdict v = Plots.look(c, level, plan, t.id(), d, x, z);
                        if (v.no().isEmpty()) {
                            return Optional.of(v);
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static void hut(ServerLevel level, Box b) {
        for (int x = b.x0(); x <= b.x1(); x++) {
            for (int z = b.z0(); z <= b.z1(); z++) {
                for (int y = b.y0(); y <= b.y1(); y++) {
                    boolean wall = x == b.x0() || x == b.x1() || z == b.z0() || z == b.z1();
                    boolean shell = wall || y == b.y0() || y == b.y1();
                    level.setBlock(new BlockPos(x, y, z), shell ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }
}
