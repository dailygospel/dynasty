package dev.dynasty.mod.gametest;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Blueprint;
import dev.dynasty.terrain.Blueprints;
import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Checks the continent as Minecraft really builds it, in a small campaign dimension that only the test server has
 * ({@code flat_all_dimensions.json} in the test resources).
 */
public final class ContinentGameTests {
    private static final int SPEED_CHUNKS = 8;
    private static final int SPEED_ROUNDS = 5;

    /** Every building the planner can use exists, has the size the planner expects, and is made of known blocks. */
    @GameTest(maxTicks = 200)
    public void everyBlueprintHasItsTemplate(GameTestHelper helper) throws IOException {
        for (Blueprint b : Blueprints.load("ostrane").all()) {
            Identifier id = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, b.id());
            var template = helper.getLevel().getServer().getStructureTemplateManager().get(id);
            helper.assertTrue(template.isPresent(), "no template for " + id);
            var size = template.orElseThrow().getSize();
            helper.assertTrue(size.getX() == b.width() && size.getY() == b.height() && size.getZ() == b.depth(),
                    id + " is " + size.toShortString() + ", its blueprint says " + b);
            // Minecraft quietly turns names it does not know into air.
            try (InputStream in = DynastyMod.class.getResourceAsStream("/data/dynasty/structure/" + b.id() + ".nbt")) {
                CompoundTag nbt = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                for (Tag t : nbt.getListOrEmpty("palette")) {
                    String block = ((CompoundTag) t).getStringOr("id", "");
                    helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(Identifier.parse(block)), id + " uses unknown block '" + block + "'");
                }
            }
        }
        helper.succeed();
    }

    /** M2 acceptance: no vanilla villages or other vanilla structures. */
    @GameTest(maxTicks = 200)
    public void noVanillaStructures(GameTestHelper helper) {
        ServerLevel level = level(helper, "continent");
        helper.assertTrue(level.getChunkSource().getGeneratorState().possibleStructureSets().isEmpty(), "structure sets are active");
        helper.assertFalse(level(helper, "vanilla").getChunkSource().getGeneratorState().possibleStructureSets().isEmpty(),
                "the check above proves nothing if vanilla has none either");
        SettlementSite site = LiveLand.model().plans().getFirst().info().site();
        for (int i = 0; i < 25; i++) {
            ChunkAccess c = level.getChunk((site.x() >> 4) + i % 5 - 2, (site.z() >> 4) + i / 5 - 2);
            helper.assertTrue(c.getAllStarts().isEmpty(), "a structure starts in " + c.getPos());
        }
        helper.succeed();
    }

    /** The buildings of a village and of a castle stand in the world where the plan, and so the map, has them. */
    @GameTest(maxTicks = 2000)
    public void settlementsAreBuiltAsPlanned(GameTestHelper helper) {
        ServerLevel level = level(helper, "continent");
        Set<Object> types = new HashSet<>();
        for (SitePlan plan : LiveLand.model().plans()) {
            if (plan.info().ruined() || !types.add(plan.info().site().type())) {
                continue;
            }
            for (SitePlan.Piece p : plan.pieces()) {
                Identifier id = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, p.blueprint().id());
                int solid = 0;
                for (int x = p.x(); x <= p.maxX(); x++) {
                    for (int z = p.z(); z <= p.maxZ(); z++) {
                        for (int y = p.y(); y < p.y() + p.blueprint().height(); y++) {
                            solid += level.getBlockState(new BlockPos(x, y, z)).isAir() ? 0 : 1;
                        }
                    }
                }
                helper.assertTrue(solid > 0, id + " is missing at " + p.x() + " " + p.y() + " " + p.z() + " in " + plan.info().name());
                if (p.blueprint().door() >= 0) {
                    BlockPos step = new BlockPos(p.doorX(), p.y(), p.doorZ());
                    helper.assertTrue(BlockPos.betweenClosedStream(step.offset(-2, -1, -2), step.offset(2, 2, 2))
                                    .anyMatch(q -> passable(level, q) && passable(level, q.above())),
                            "the way into " + id + " is blocked at " + step.toShortString());
                }
            }
        }
        helper.assertTrue(types.size() == 3, "expected a village, a castle and a town, saw " + types);
        helper.succeed();
    }

    /** M2 acceptance on real blocks: walks the shortest road of the continent from one settlement into the next. */
    @GameTest(maxTicks = 2000)
    public void aRoadCanBeWalkedFromEndToEnd(GameTestHelper helper) {
        ServerLevel level = level(helper, "continent");
        LandModel land = LiveLand.model();
        Road road = land.map().roads().stream().min(Comparator.comparingInt(r -> r.points().size())).orElseThrow();
        SettlementSite from = land.map().site(road.from());
        SettlementSite to = land.map().site(road.to());
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(-8, 0, -8, 8, 0, 8)) {
            int x = from.x() + p.getX();
            int z = from.z() + p.getZ();
            BlockPos at = new BlockPos(x, walk(x, z), z);
            if (onRoad(x, z) && passable(level, at) && passable(level, at.above()) && seen.add(at)) {
                queue.add(at);
            }
        }
        helper.assertFalse(queue.isEmpty(), "no road starts at " + from);
        double best = Double.MAX_VALUE;
        BlockPos closest = BlockPos.ZERO;
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            double left = Math.hypot(at.getX() - to.x(), at.getZ() - to.z());
            if (left < 8) {
                helper.succeed();
                return;
            }
            if (left < best) {
                best = left;
                closest = at;
            }
            for (var d : Direction.Plane.HORIZONTAL) {
                int x = at.getX() + d.getStepX();
                int z = at.getZ() + d.getStepZ();
                if (!onRoad(x, z) || Math.hypot(x - from.x(), z - from.z()) + Math.hypot(x - to.x(), z - to.z()) > 1500) {
                    continue;
                }
                for (int dy = 1; dy >= -2; dy--) {
                    BlockPos next = new BlockPos(x, at.getY() + dy, z);
                    if (passable(level, next) && passable(level, next.above()) && !passable(level, next.below())
                            && (dy < 1 || passable(level, at.above(2)))) {
                        if (seen.add(next)) {
                            queue.add(next);
                        }
                        break;
                    }
                }
            }
        }
        helper.fail("blocked at " + closest.toShortString() + " on the way from " + from + " to " + to);
    }

    /** M2 performance target: a chunk takes at most 1.5 times as long as a vanilla one. */
    @GameTest(maxTicks = 4000)
    public void chunksAreBuiltFastEnough(GameTestHelper helper) {
        ServerLevel ours = level(helper, "continent");
        ServerLevel vanilla = level(helper, "vanilla");
        generate(ours, 60, 60);
        generate(vanilla, 60, 60);
        double[] ratios = new double[SPEED_ROUNDS];
        double[] mine = new double[SPEED_ROUNDS];
        double[] theirs = new double[SPEED_ROUNDS];
        for (int i = 0; i < SPEED_ROUNDS; i++) {
            // Across the middle of the continent, where the land is.
            int cx = -40 + i * 16;
            mine[i] = generate(ours, cx, 10);
            theirs[i] = generate(vanilla, cx, 10);
            ratios[i] = mine[i] / theirs[i];
        }
        DynastyMod.LOG.info("Milliseconds per chunk, ours {} and vanilla {}", Arrays.toString(mine), Arrays.toString(theirs));
        Arrays.sort(ratios);
        Arrays.sort(mine);
        double ratio = ratios[SPEED_ROUNDS / 2];
        DynastyMod.LOG.info("Chunk generation: {} ms per chunk, {} times vanilla (range {} to {})",
                "%.1f".formatted(mine[SPEED_ROUNDS / 2]), "%.2f".formatted(ratio), "%.2f".formatted(ratios[0]),
                "%.2f".formatted(ratios[SPEED_ROUNDS - 1]));
        helper.assertTrue(ratio <= 1.5, "chunks take " + ratio + " times as long as vanilla");
        helper.succeed();
    }

    /** Milliseconds per chunk for a square of untouched chunks. */
    private static double generate(ServerLevel level, int cx, int cz) {
        long begin = System.nanoTime();
        for (int i = 0; i < SPEED_CHUNKS * SPEED_CHUNKS; i++) {
            level.getChunk(cx + i % SPEED_CHUNKS, cz + i / SPEED_CHUNKS, ChunkStatus.FULL, true);
        }
        return (System.nanoTime() - begin) / 1e6 / (SPEED_CHUNKS * SPEED_CHUNKS);
    }

    private static ServerLevel level(GameTestHelper helper, String name) {
        ServerLevel level = helper.getLevel().getServer().getLevel(
                ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dynasty-gametest", name)));
        helper.assertTrue(level != null, "test dimension " + name + " is missing");
        return level;
    }

    private static boolean onRoad(int x, int z) {
        return land(x, z).cover(LiveLand.column(x, z)).isRoad();
    }

    private static int walk(int x, int z) {
        return land(x, z).walk(LiveLand.column(x, z));
    }

    private static LandChunk land(int x, int z) {
        return LiveLand.chunk(x >> 4, z >> 4);
    }

    /** Whether a walker's body fits: air, plants, slabs underfoot, and doors and gates, which open. */
    private static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.is(BlockTags.DOORS) || s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock) {
            return true;
        }
        VoxelShape shape = s.getCollisionShape(level, pos);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.5 && s.getFluidState().isEmpty();
    }
}
