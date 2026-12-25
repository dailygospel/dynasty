package dev.dynasty.mod.gametest;

import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.mod.worldgen.SettlementBuilder;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The places under the land as the world really builds them. */
public final class DelveGameTests {
    /** One of every kind; with {@code -Ddynasty.flaws.everywhere=true} all there are. */
    private static List<Delve> some() {
        if (Boolean.getBoolean("dynasty.flaws.everywhere")) {
            return LiveLand.model().delves();
        }
        Map<String, Delve> out = new LinkedHashMap<>();
        LiveLand.model().delves().forEach(d -> out.putIfAbsent(d.kind(), d));
        return List.copyOf(out.values());
    }

    /** M10 acceptance: every dungeon can be finished. From the step before the door one can walk to every foe, chest and lamp, and nothing in it is out of place. */
    @GameTest(maxTicks = 6000)
    public void delvesCanBeWalkedToTheirEnd(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        List<String> wrong = new ArrayList<>();
        Set<String> kinds = Set.of("vault", "barrow", "mine", "lair", "well", "crypt");
        some().stream().map(Delve::kind).forEach(k -> helper.assertTrue(kinds.contains(k), "what is a " + k + "?"));
        helper.assertTrue(some().size() >= kinds.size(), "this world lacks a kind of dungeon");
        for (Delve d : some()) {
            BlockPos[] box = box(d);
            load(level, box);
            Surveyor eye = new Surveyor(level, box[0], box[1]);
            List<Surveyor.Flaw> all = new ArrayList<>(eye.floating());
            all.addAll(eye.looseTimber());
            all.addAll(eye.restless());
            all.addAll(eye.halves());
            // Caves around it are as rough as nature made them.
            all.removeIf(f -> d.at(f.pos().getX(), f.pos().getY(), f.pos().getZ()) == null);
            Spot step = d.step();
            Set<BlockPos> walk = eye.walk(List.of(new BlockPos(step.x(), step.y(), step.z())), Surveyor.JUMP);
            for (Delve.Room r : d.rooms()) {
                for (Anchor a : r.piece().blueprint().anchors()) {
                    if (Set.of("foe", "chief", "lord", "help", "home", "cache/store", "cache/hoard", "lamp/0", "lamp/1", "lamp/2", "lamp/3").contains(a.kind())) {
                        Spot s = r.piece().spot(a);
                        BlockPos at = new BlockPos(s.x(), s.y(), s.z());
                        if (BlockPos.betweenClosedStream(at.offset(-2, -2, -2), at.offset(2, 1, 2)).noneMatch(walk::contains)) {
                            all.add(new Surveyor.Flaw("out of reach", at, a.kind()));
                        }
                    }
                }
            }
            for (Surveyor.Flaw f : all) {
                Delve.Room r = d.at(f.pos().getX(), f.pos().getY(), f.pos().getZ());
                wrong.add(d.kind() + " " + d.place() + " " + (r == null ? "" : r.piece().blueprint().id() + " turned " + r.piece().turns() + " " + f.pos().subtract(new BlockPos(r.piece().x(), r.piece().y(), r.piece().z())).toShortString()) + ": " + f);
            }
        }
        wrong.stream().limit(60).forEach(w -> System.out.println("[delve] " + w));
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " faults, the first: " + (wrong.isEmpty() ? "" : wrong.getFirst()));
        helper.succeed();
    }

    /** Land that was made before there were such places gets them, room by room, and stands afterwards as if it always had. */
    @GameTest(maxTicks = 2000)
    public void oldLandGetsItsDelves(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Delve d = LiveLand.model().delves().getLast();
        load(level, box(d));
        for (Delve.Room r : d.rooms()) {
            SitePlan.Piece p = r.piece();
            helper.assertTrue(SettlementBuilder.stands(level, p), p.blueprint().id() + " was not built with the land");
            BlockPos.betweenClosed(new BlockPos(p.x(), p.y() - p.blueprint().sink(), p.z()), new BlockPos(p.maxX(), p.y() + p.blueprint().height(), p.maxZ()))
                    .forEach(q -> level.setBlock(q, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            helper.assertFalse(SettlementBuilder.stands(level, p), "bare rock passes for " + p.blueprint().id());
            SettlementBuilder.raise(level, p);
            helper.assertTrue(SettlementBuilder.stands(level, p), p.blueprint().id() + " was not raised");
        }
        helper.succeed();
    }

    private static BlockPos[] box(Delve d) {
        int[] lo = {d.x() - 10, d.y() - 6, d.z() - 10};
        int[] hi = {d.x() + 10, d.y() + 12, d.z() + 10};
        for (SitePlan.Piece p : d.pieces()) {
            lo = new int[] {Math.min(lo[0], p.x() - 2), Math.min(lo[1], p.y() - p.blueprint().sink() - 2), Math.min(lo[2], p.z() - 2)};
            hi = new int[] {Math.max(hi[0], p.maxX() + 2), Math.max(hi[1], p.y() + p.blueprint().height() + 2), Math.max(hi[2], p.maxZ() + 2)};
        }
        return new BlockPos[] {new BlockPos(lo[0], lo[1], lo[2]), new BlockPos(hi[0], hi[1], hi[2])};
    }

    private static void load(ServerLevel level, BlockPos[] box) {
        for (int x = (box[0].getX() >> 4) - 1; x <= (box[1].getX() >> 4) + 1; x++) {
            for (int z = (box[0].getZ() >> 4) - 1; z <= (box[1].getZ() >> 4) + 1; z++) {
                level.getChunk(x, z);
            }
        }
    }
}
