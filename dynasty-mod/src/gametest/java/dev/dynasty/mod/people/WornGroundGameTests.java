package dev.dynasty.mod.people;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.gametest.ContinentGameTests;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.terrain.Trails;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Ground wears where people pass, also where nobody sees them, and grows over once they stay away. */
public final class WornGroundGameTests {
    private static final Set<Block> TRODDEN = Set.of(Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.RED_SANDSTONE, Blocks.PACKED_MUD);

    /** A way between neighbours shows after some days in which nobody was near, and leaves alone what belongs to somebody. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:alone")
    public void neighboursWearAWay(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        WornGround w = ground(helper, c);
        int t = first(w, Trails.Kind.SHORTCUT, c);
        Trails.Trail way = w.trails().all().get(t);
        List<LevelChunk> chunks = chunks(helper, way, 0, way.x().length);
        List<Block[]> before = chunks.stream().map(WornGroundGameTests::surface).toList();
        chunks.forEach(w::paint);
        helper.assertTrue(changed(chunks, before) == 0, "nobody has gone there yet, but something has changed");

        w.pass(5);
        chunks.forEach(w::paint);
        int soon = changed(chunks, before);
        w.pass(15);
        chunks.forEach(w::paint);
        int late = changed(chunks, before);
        helper.assertTrue(w.use()[t] > 0.6, "neighbours use their way only " + w.use()[t]);
        helper.assertTrue(soon > 0 && late > soon && late > way.length() * 0.7, "a way of " + (int) way.length() + " blocks has " + soon + " worn ones after 5 days and " + late + " after 20; the ground is " + kinds(w, chunks));
        for (int i = 0; i < chunks.size(); i++) {
            BitSet wild = w.wild(chunks.get(i).getPos().x(), chunks.get(i).getPos().z());
            Block[] now = surface(chunks.get(i));
            for (int o = 0; o < 256; o++) {
                helper.assertTrue(wild.get(o) || now[o] == before.get(i)[o], "somebody's ground was worn in " + chunks.get(i).getPos() + ", " + before.get(i)[o] + " is " + now[o]);
                helper.assertTrue(now[o] == before.get(i)[o] || TRODDEN.contains(now[o]), before.get(i)[o] + " has become " + now[o]);
            }
        }
        // Nothing is ever worn inside a settlement, on a road or in a field.
        for (int end : new int[] {way.from(), way.to()}) {
            var site = c.plan(new SettlementId(end)).info().site();
            helper.assertTrue(w.wild(site.x() >> 4, site.z() >> 4).isEmpty(), "the middle of settlement " + end + " counts as wild");
        }
        helper.succeed();
    }

    /** Once a cellar is cleared people come to see it; if they stop, the ground is as it was, apart from where somebody dug. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:alone")
    public void whatNobodyUsesGrowsOver(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        WornGround w = ground(helper, c);
        int t = first(w, Trails.Kind.DOOR, c);
        Trails.Trail way = w.trails().all().get(t);
        List<LevelChunk> chunks = chunks(helper, way, 0, way.x().length);
        List<Block[]> before = chunks.stream().map(WornGroundGameTests::surface).toList();
        String mark = "delve/" + way.from() + "/lord";
        boolean had = c.marks().contains(mark);
        c.marks().add(mark);
        try {
            helper.assertTrue(dev.dynasty.mod.vault.DelveDirector.isCleared(c, way.from()), "the test does not know how a cleared cellar is marked");
            w.pass(12);
            chunks.forEach(w::paint);
            helper.assertTrue(changed(chunks, before) > way.length() * 0.5, "of " + (int) way.length() + " blocks only " + changed(chunks, before) + " are worn");
        } finally {
            if (!had) {
                c.marks().remove(mark);
            }
        }
        // Somebody lays a stone in it.
        LevelChunk mine = null;
        BlockPos stone = null;
        for (int i = 0; i < chunks.size() && stone == null; i++) {
            Block[] now = surface(chunks.get(i));
            for (int o = 0; o < 256 && stone == null; o++) {
                if (now[o] != before.get(i)[o]) {
                    mine = chunks.get(i);
                    stone = top(mine, o);
                }
            }
        }
        level(helper).setBlock(stone, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
        w.keep(stone);
        w.pass(30);
        chunks.forEach(w::paint);
        int left = changed(chunks, before);
        helper.assertTrue(left == 1 && mine.getBlockState(stone).is(Blocks.COBBLESTONE), left + " blocks are not as they were, and there should be one, " + mine.getBlockState(stone));
        helper.succeed();
    }

    /** Whoever goes the same way again and again sees it; it is kept with the chunk, and heals. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:alone")
    public void feetWearTheGround(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        WornGround w = ground(helper, c);
        LevelChunk chunk = null;
        int o = -1;
        // Which way is taken depends on the wars of the day, and some lead through nothing but woods or sand.
        for (Trails.Trail way : w.trails().all().stream().filter(t -> t.kind() == Trails.Kind.SHORTCUT).sorted(Comparator.comparingDouble(Trails.Trail::length)).limit(12).toList()) {
            for (LevelChunk k : chunk == null ? chunks(helper, way, way.x().length / 3, way.x().length) : List.<LevelChunk>of()) {
                Block[] now = surface(k);
                BitSet wild = w.wild(k.getPos().x(), k.getPos().z());
                for (int i = 0; i < 256 && o < 0; i++) {
                    if (wild.get(i) && (now[i] == Blocks.GRASS_BLOCK || now[i] == Blocks.SNOW_BLOCK) && k.getBlockState(top(k, i).above()).isAir()) {
                        chunk = k;
                        o = i;
                    }
                }
            }
        }
        helper.assertTrue(chunk != null, "no grass beside any way");
        // As it is when a chunk is loaded: whatever another test has left there is as old as it is.
        w.paint(chunk);
        BlockPos at = top(chunk, o);
        Block was = chunk.getBlockState(at).getBlock();
        for (int i = 0; i < 20; i++) {
            w.tread(at.getX(), at.getZ(), at.getY() + 1, 3);
        }
        w.settle();
        helper.assertTrue(chunk.getBlockState(at).is(was), "twenty passers-by have done this already: " + chunk.getBlockState(at));
        for (int i = 0; i < 80; i++) {
            w.tread(at.getX(), at.getZ(), at.getY() + 1, 3);
            w.settle();
        }
        helper.assertTrue(TRODDEN.contains(chunk.getBlockState(at).getBlock()), "a hundred have gone there, and it is " + chunk.getBlockState(at));
        // Under a bridge or on it nobody treads on the grass.
        BlockPos other = top(chunk, (o + 37) & 255);
        for (int i = 0; i < 100; i++) {
            w.tread(other.getX(), other.getZ(), other.getY() + 5, 3);
        }

        var codec = WornGround.WORN.persistenceCodec();
        var worn = chunk.getAttached(WornGround.WORN);
        var nbt = codec.encodeStart(NbtOps.INSTANCE, worn).getOrThrow();
        chunk.setAttached(WornGround.WORN, codec.parse(NbtOps.INSTANCE, nbt).getOrThrow());
        w.settle();
        w.pass(2);
        Arrays.fill(w.use(), 0);
        w.paint(chunk);
        helper.assertTrue(TRODDEN.contains(chunk.getBlockState(at).getBlock()), "saved and loaded, it is forgotten: " + chunk.getBlockState(at));
        w.pass(40);
        Arrays.fill(w.use(), 0);
        w.paint(chunk);
        helper.assertTrue(chunk.getBlockState(at).is(was), "after forty days it is still " + chunk.getBlockState(at));
        helper.assertTrue(!chunk.hasAttached(WornGround.WORN), "a chunk where nothing is worn remembers something");
        helper.succeed();
    }

    /** A hundred and fifty people across country, and the ground they tread, take no time worth mentioning. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:alone")
    public void aHostOnTheMarchCostsNothing(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        WornGround w = ground(helper, c);
        Trails.Trail way = w.trails().all().get(first(w, Trails.Kind.SHORTCUT, c));
        List<LevelChunk> chunks = chunks(helper, way, 0, way.x().length);
        ServerLevel level = level(helper);
        // Chunks that come back from the disk have forgotten what the land is like.
        for (int i = 0; i < 70; i++) {
            LiveLand.chunk(9000 + i, 9000 + i);
        }
        int ticks = 1200;
        long most = 0;
        long all = 0;
        for (int tick = 0; tick < ticks; tick++) {
            long from = System.nanoTime();
            for (int man = tick & 3; man < 150; man += 4) {
                int i = Math.clamp(tick / 8 + man / 10, 0, way.x().length - 1);
                int x = (int) way.x()[i] + man % 6;
                int z = (int) way.z()[i] + man % 5;
                LevelChunk k = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                if (k != null) {
                    w.tread(x, z, k.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1, 3);
                }
            }
            w.settle();
            if (tick % 40 == 0) {
                w.paint(chunks.get(tick / 40 % chunks.size()));
            }
            long took = System.nanoTime() - from;
            all += took;
            most = Math.max(most, took);
        }
        double mean = all / 1e6 / ticks;
        DynastyMod.LOG.info("[trails] a host of 150: {} ms a tick on average, {} ms at most, over {} ticks", String.format("%.4f", mean), String.format("%.2f", most / 1e6), ticks);
        helper.assertTrue(mean < 0.5, "treading takes " + mean + " ms a tick");
        helper.succeed();
    }

    private static ServerLevel level(GameTestHelper helper) {
        return ContinentGameTests.level(helper, "continent");
    }

    /** Ground on which nobody has gone yet. */
    private static WornGround ground(GameTestHelper helper, Campaign c) {
        WornGround w = new WornGround(c, level(helper));
        w.begin();
        Arrays.fill(w.use(), 0);
        return w;
    }

    /** The shortest way of a kind that is long enough to be one, and has not been taken by another test. */
    private static int first(WornGround w, Trails.Kind kind, Campaign c) {
        List<Trails.Trail> all = w.trails().all();
        int best = -1;
        for (int i = 0; i < all.size(); i++) {
            Trails.Trail t = all.get(i);
            if (t.kind() == kind && t.length() > 60 && (best < 0 || t.length() < all.get(best).length()) && (kind != Trails.Kind.SHORTCUT || peace(c, t))) {
                best = i;
            }
        }
        return best;
    }

    private static boolean peace(Campaign c, Trails.Trail t) {
        var state = c.sim().state();
        var a = state.settlements().get(new SettlementId(t.from()));
        var b = state.settlements().get(new SettlementId(t.to()));
        return !a.ruined() && !b.ruined() && state.kingdomOf(a).equals(state.kingdomOf(b));
    }

    private static List<LevelChunk> chunks(GameTestHelper helper, Trails.Trail way, int from, int to) {
        List<LevelChunk> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int i = from; i < to; i++) {
            int cx = (int) Math.floor(way.x()[i]) >> 4;
            int cz = (int) Math.floor(way.z()[i]) >> 4;
            if (seen.add((long) cx << 32 | cz & 0xffffffffL)) {
                out.add(level(helper).getChunk(cx, cz));
            }
        }
        return out;
    }

    /** What lies on top where it belongs to nobody, for whoever wonders why nothing wears. */
    private static java.util.Map<String, Integer> kinds(WornGround w, List<LevelChunk> chunks) {
        java.util.Map<String, Integer> out = new java.util.TreeMap<>();
        for (LevelChunk k : chunks) {
            BitSet wild = w.wild(k.getPos().x(), k.getPos().z());
            Block[] now = surface(k);
            for (int o = 0; o < 256; o++) {
                out.merge(wild.get(o) ? now[o].getDescriptionId() : "owned", 1, Integer::sum);
            }
        }
        return out;
    }

    private static BlockPos top(LevelChunk k, int o) {
        return new BlockPos(k.getPos().getMinBlockX() + (o & 15), k.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, o & 15, o >> 4), k.getPos().getMinBlockZ() + (o >> 4));
    }

    private static Block[] surface(LevelChunk k) {
        Block[] out = new Block[256];
        for (int o = 0; o < 256; o++) {
            out[o] = k.getBlockState(top(k, o)).getBlock();
        }
        return out;
    }

    private static int changed(List<LevelChunk> chunks, List<Block[]> before) {
        int out = 0;
        for (int i = 0; i < chunks.size(); i++) {
            Block[] now = surface(chunks.get(i));
            for (int o = 0; o < 256; o++) {
                out += now[o] == before.get(i)[o] ? 0 : 1;
            }
        }
        return out;
    }
}
