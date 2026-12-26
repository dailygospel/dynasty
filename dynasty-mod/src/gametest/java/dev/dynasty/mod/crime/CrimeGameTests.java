package dev.dynasty.mod.crime;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.gametest.ContinentGameTests;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.mod.worldgen.SettlementBuilder;
import dev.dynasty.rpg.crime.Loot;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** Barrels that hold something, and cells that hold somebody. */
public final class CrimeGameTests {
    /** In every kind of place the containers stand where they are looked for, and nearly all of them hold something. */
    @GameTest(maxTicks = 4000)
    public void everyPlaceHasSomethingToSteal(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Set<SettlementType> seen = new HashSet<>();
        for (SitePlan plan : LiveLand.model().plans()) {
            if (plan.info().ruined() || !seen.add(plan.info().site().type())) {
                continue;
            }
            Map<String, Integer> full = new HashMap<>();
            for (SitePlan.Piece p : plan.pieces()) {
                if (Cell.of(CampaignManager.campaign(), plan.info().site().id()).filter(cell -> cell.room().equals(p)).isPresent()) {
                    // The other test may have made a cell of it already, and a cell has no chests.
                    continue;
                }
                String stash = Campaign.rules().loot().kind(p.blueprint().function());
                for (BlockPos at : SettlementBuilder.find(level, p, Blocks.BARREL, Blocks.CHEST)) {
                    helper.assertTrue(level.getBlockState(at).is(Blocks.BARREL) || level.getBlockState(at).is(Blocks.CHEST),
                            p.blueprint().id() + " should have a container at " + at.toShortString() + ", there is " + level.getBlockState(at));
                    Stores.fill(level, at, new Stores.Store(Stores.Owner.TOWN, plan, -1, stash));
                    RandomizableContainerBlockEntity box = (RandomizableContainerBlockEntity) level.getBlockEntity(at);
                    helper.assertFalse(box.isEmpty(), "nothing in " + at.toShortString());
                    full.merge(stash, 1, Integer::sum);
                    // Whoever empties it finds it empty the next time.
                    box.clearContent();
                    Stores.fill(level, at, new Stores.Store(Stores.Owner.TOWN, plan, -1, stash));
                    helper.assertTrue(box.isEmpty(), at.toShortString() + " fills itself while one looks");
                }
            }
            helper.assertTrue(full.getOrDefault(Loot.ANY, 0) > 0 || plan.info().site().type() == SettlementType.CASTLE, "no home in " + plan.info().name() + " has a barrel: " + full);
            helper.assertTrue(full.size() > 1, plan.info().name() + " only has " + full);
        }
        helper.assertTrue(seen.size() == 3, "saw only " + seen);
        helper.succeed();
    }

    /** From every kind of place there is a way to a cell; nobody walks out of it while the door is shut, and everybody does once it is open. */
    @GameTest(maxTicks = 4000)
    public void cellsHoldWhoeverIsInThem(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Campaign c = CampaignManager.campaign();
        Set<String> tried = new HashSet<>();
        for (SitePlan plan : c.land().plans()) {
            helper.assertTrue(Cell.near(c, plan.info().site().id()).isPresent(), "thieves go free in " + plan.info().name());
            if (plan.info().ruined() || tried.size() >= 10) {
                continue;
            }
            // Those under the ground first, and then the towers of campaigns in which nobody could dig, each kind turned every way there is.
            Cell cell = Cell.every(c, plan.info().site().id()).stream().filter(x -> !tried.contains(x.room().blueprint().id() + x.room().turns())).findFirst().orElse(null);
            if (cell == null) {
                continue;
            }
            tried.add(cell.room().blueprint().id() + cell.room().turns());
            // Twice: the second prisoner finds it as the first did.
            for (int i = 0; i < 2; i++) {
                cell.prepare(level);
                BlockPos in = BlockPos.containing(cell.inside());
                String where = cell.room().blueprint().id() + " in " + plan.info().name();
                helper.assertTrue(cell.holds(in) && free(level, in) && free(level, in.above()), "no room in " + where);
                Set<BlockPos> shut = reach(level, in);
                helper.assertFalse(shut.contains(cell.outside()), "one can walk out of " + where);
                helper.assertTrue(shut.size() >= 12 && shut.stream().allMatch(cell::holds), "the cell of " + where + " has " + shut.size() + " blocks of room");
                cell.open(level, true);
                Set<BlockPos> open = reach(level, in);
                helper.assertTrue(open.contains(cell.outside()), "the open door of " + where + " leads nowhere");
                helper.assertTrue(open.stream().anyMatch(p -> p.distManhattan(cell.box()) == 1), "nobody gets to the box in " + where);
                if (!cell.isTower()) {
                    continue;
                }
                helper.assertTrue(level.getBlockState(cell.outside()).canSurvive(level, cell.outside()), "the ladder of " + where + " hangs in the air");
                for (BlockPos up = cell.outside(); up.getY() < cell.outside().getY() + 7; up = up.above()) {
                    helper.assertTrue(level.getBlockState(up).getBlock() instanceof LadderBlock, "the ladder of " + where + " ends at " + up.toShortString());
                }
            }
        }
        helper.assertTrue(tried.size() > 2, "only tried " + tried);
        helper.succeed();
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    /** An open door only fills the edge of its block. */
    private static boolean passable(ServerLevel level, BlockPos p) {
        var s = level.getBlockState(p);
        return free(level, p) || s.is(Blocks.LADDER) || s.is(Blocks.IRON_DOOR) && s.getValue(net.minecraft.world.level.block.DoorBlock.OPEN) || !Block.isShapeFullBlock(s.getCollisionShape(level, p))
                && s.is(dev.dynasty.mod.block.DynastyBlocks.THATCH_SLAB);
    }

    private static Set<BlockPos> reach(ServerLevel level, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>(Set.of(from));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen);
        while (!queue.isEmpty() && seen.size() < 400) {
            BlockPos at = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos p = at.relative(d);
                if (passable(level, p) && seen.add(p)) {
                    queue.add(p);
                }
            }
        }
        return seen;
    }
}
