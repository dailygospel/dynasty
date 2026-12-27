package dev.dynasty.mod.worldgen;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.gametest.ContinentGameTests;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** One can go down there, everywhere, and out again by the way nobody talks about. */
public final class CellarGameTests {
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Every room, bed and workplace below is reached from the stair, and an undercroft from the boulders outside the walls as well. */
    @GameTest(maxTicks = 8000, environment = "dynasty-gametest:cellars")
    public void cellarsCanBeWalked(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Map<SettlementType, Integer> seen = new EnumMap<>(SettlementType.class);
        for (SitePlan plan : CampaignManager.campaign().land().plans()) {
            if (plan.info().ruined() || seen.merge(plan.info().site().type(), 1, Integer::sum) > 2) {
                continue;
            }
            helper.assertTrue(Cellars.ready(level, plan), "nothing under " + plan.info().name());
            walk(helper, level, plan);
        }
        helper.assertTrue(seen.size() == 3, "saw only " + seen);
        helper.succeed();
    }

    /** Land from before is dug out when somebody comes, unless they keep something there. */
    @GameTest(maxTicks = 8000, environment = "dynasty-gametest:cellars")
    public void oldLandIsDugOut(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Campaign c = CampaignManager.campaign();
        for (SettlementType type : SettlementType.values()) {
            // The last of each kind, so that the other test has land of its own.
            SitePlan plan = c.land().plans().reversed().stream().filter(p -> !p.info().ruined() && p.info().site().type() == type && !p.below().isEmpty()).findFirst().orElseThrow();
            bury(level, plan);
            BlockPos hoard = new BlockPos(plan.below().getFirst().x() + 5, plan.info().site().groundY() - 9, plan.below().getFirst().z() + 5);
            level.setBlock(hoard, Blocks.CHEST.defaultBlockState(), QUIET);
            helper.assertFalse(Cellars.ready(level, plan), "somebody's chest under " + plan.info().name() + " was dug away");
            helper.assertTrue(level.getBlockState(hoard).is(Blocks.CHEST), "the chest is gone");
            level.setBlock(hoard, Blocks.STONE.defaultBlockState(), QUIET);
            Cellars.forget(plan);
            helper.assertTrue(Cellars.ready(level, plan), "nobody digs under " + plan.info().name());
            walk(helper, level, plan);
        }
        helper.succeed();
    }

    /** Lamps that older versions put in people's way are taken down, and the street is whole again. */
    @GameTest(maxTicks = 8000, environment = "dynasty-gametest:cellars")
    public void lampsMakeWay(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        SitePlan.Piece lamp = CampaignManager.campaign().land().plans().stream().filter(p -> !p.info().ruined()).flatMap(p -> p.misplaced().stream()).findFirst().orElseThrow();
        BlockPos foot = new BlockPos(lamp.x(), lamp.y() - 1, lamp.z());
        helper.assertFalse(SettlementBuilder.stands(level, lamp), "the lamp at " + foot.toShortString() + " still stands in new land");
        SettlementBuilder.raise(level, lamp);
        helper.assertTrue(SettlementBuilder.stands(level, lamp), "no lamp");
        Cellars.remove(level, lamp);
        for (BlockPos p : SettlementBuilder.parts(level, lamp).keySet()) {
            helper.assertTrue(p.getY() < lamp.y() ? level.getBlockState(p).isSolidRender() : level.getBlockState(p).isAir(), "left at " + p.toShortString() + ": " + level.getBlockState(p));
        }
        helper.succeed();
    }

    private static void bury(ServerLevel level, SitePlan plan) {
        int ground = plan.info().site().groundY();
        for (SitePlan.Piece p : plan.below()) {
            SettlementBuilder.parts(level, p, true).keySet()
                    .forEach(at -> level.setBlock(at, (at.getY() < ground - 1 ? Blocks.STONE : at.getY() < ground ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), QUIET));
        }
        // Boulders lie where the land is higher or lower.
        plan.below().stream().filter(p -> p.blueprint().id().endsWith("drain_mouth")).forEach(p -> SettlementBuilder.parts(level, p, true).keySet()
                .forEach(at -> level.setBlock(at, (at.getY() < p.y() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), QUIET)));
        Cellars.forget(plan);
    }

    private static void walk(GameTestHelper helper, ServerLevel level, SitePlan plan) {
        String where = " under " + plan.info().name() + " (" + plan.info().site().type() + ")";
        BlockPos top = spot(plan, "top");
        Set<BlockPos> reached = reach(level, top);
        helper.assertTrue(reached.contains(spot(plan, "foot")), "the stair does not lead down" + where);
        for (SitePlan.Piece p : plan.below()) {
            for (Anchor a : p.blueprint().anchors()) {
                Spot s = p.spot(a);
                BlockPos at = new BlockPos(s.x(), s.y(), s.z());
                boolean near = reached.contains(at) || Direction.Plane.HORIZONTAL.stream().anyMatch(d -> reached.contains(at.relative(d)));
                helper.assertTrue(near, "nobody gets to the " + a.kind() + " at " + at.toShortString() + where + ", " + level.getBlockState(at));
            }
        }
        // From the turret's door one steps out into the open.
        helper.assertTrue(reached.stream().anyMatch(p -> p.getY() >= plan.info().site().groundY() && outdoors(level, p)), "the turret has no way out" + where);
        List<SitePlan.Piece> mouths = plan.below().stream().filter(p -> p.blueprint().id().endsWith("drain_mouth")).toList();
        helper.assertTrue(mouths.size() == (plan.info().site().type() == SettlementType.CASTLE ? 1 : 0), mouths.size() + " drains" + where);
        for (SitePlan.Piece m : mouths) {
            helper.assertTrue(reached.contains(new BlockPos(m.x() + 2, m.y(), m.z() + 2)), "the drain does not come out" + where);
            BlockPos in = new BlockPos(m.x() + 2, m.y(), m.z() + 2);
            helper.assertTrue(reach(level, in).stream().anyMatch(p -> outdoors(level, p) && p.distManhattan(in) < 9), "the hatch is walled in" + where);
        }
        // Water would find its way in if anything were open to a moat or a river.
        helper.assertTrue(reached.stream().filter(p -> p.getY() < plan.info().site().groundY() - 1).allMatch(p -> level.getFluidState(p).isEmpty()), "it is wet" + where);
    }

    private static BlockPos spot(SitePlan plan, String kind) {
        return plan.below().stream().flatMap(p -> p.blueprint().anchors().stream().filter(a -> a.kind().equals(kind)).map(p::spot)).findFirst()
                .map(s -> new BlockPos(s.x(), s.y(), s.z())).orElseThrow();
    }

    /** Asks the land and not the light, which lags behind when a whole turret is put up at once. */
    private static boolean outdoors(ServerLevel level, BlockPos p) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) <= p.getY();
    }

    private static boolean open(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() || s.is(BlockTags.DOORS) || s.is(BlockTags.CLIMBABLE) || s.is(BlockTags.TRAPDOORS) && s.is(Blocks.SPRUCE_TRAPDOOR)
                || s.is(BlockTags.WOODEN_TRAPDOORS) || s.is(BlockTags.BEDS);
    }

    /** Where somebody two blocks tall can walk, step up a block or climb. */
    private static Set<BlockPos> reach(ServerLevel level, BlockPos from) {
        return tread(level, from).keySet();
    }

    /**
     * The shortest way under the ground on foot.
     *
     * @param level level
     * @param from first block, out of doors or not
     * @param to last block
     * @return every block between them and both of them; empty if there is no way
     */
    public static List<BlockPos> way(ServerLevel level, BlockPos from, BlockPos to) {
        Map<BlockPos, BlockPos> before = tread(level, from);
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos at = before.containsKey(to) ? to : null; at != null; at = at.equals(from) ? null : before.get(at)) {
            out.addFirst(at);
        }
        return out;
    }

    /**
     * @param level level
     * @param plan a castle
     * @return a block in the open beside the hatch of its drain
     */
    public static BlockPos hatch(ServerLevel level, SitePlan plan) {
        SitePlan.Piece m = plan.below().stream().filter(p -> p.blueprint().id().endsWith("drain_mouth")).findFirst().orElseThrow();
        BlockPos in = new BlockPos(m.x() + 2, m.y(), m.z() + 2);
        return reach(level, in).stream().filter(p -> outdoors(level, p) && !way(level, p, in).isEmpty()).min(Comparator.comparingDouble(in::distSqr)).orElseThrow();
    }

    /** Every block that can be reached, and the one it is reached from. */
    private static Map<BlockPos, BlockPos> tread(ServerLevel level, BlockPos from) {
        Map<BlockPos, BlockPos> seen = new HashMap<>(Map.of(from, from));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen.keySet());
        while (!queue.isEmpty() && seen.size() < 6000) {
            BlockPos at = queue.poll();
            if (outdoors(level, at) && !at.equals(from)) {
                // Out of doors one could go on for ever.
                continue;
            }
            boolean climbs = level.getBlockState(at).is(BlockTags.CLIMBABLE);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                for (int up = -3; up <= 1; up++) {
                    step(level, at.relative(d).above(up), at, up, seen, queue);
                }
            }
            if (climbs || level.getBlockState(at.below()).is(BlockTags.CLIMBABLE) || level.getBlockState(at.below()).is(BlockTags.TRAPDOORS)) {
                for (int up : new int[] {-1, 1}) {
                    BlockPos p = at.above(up);
                    if (open(level, p) && seen.putIfAbsent(p, at) == null) {
                        queue.add(p);
                    }
                }
            }
        }
        return seen;
    }

    private static void step(ServerLevel level, BlockPos p, BlockPos from, int up, Map<BlockPos, BlockPos> seen, ArrayDeque<BlockPos> queue) {
        if (seen.containsKey(p) || !open(level, p) && !level.getBlockState(p).is(BlockTags.STAIRS) || !open(level, p.above())) {
            return;
        }
        boolean stands = level.getBlockState(p).is(BlockTags.STAIRS) || !open(level, p.below()) || level.getBlockState(p).is(BlockTags.CLIMBABLE)
                || level.getBlockState(p.below()).is(BlockTags.CLIMBABLE) || level.getBlockState(p.below()).is(BlockTags.TRAPDOORS);
        BlockPos high = up > 0 ? from.above(2) : p.above(2);
        if (stands && (up == 0 || open(level, high)) && seen.putIfAbsent(p, from) == null) {
            queue.add(p);
        }
    }
}
