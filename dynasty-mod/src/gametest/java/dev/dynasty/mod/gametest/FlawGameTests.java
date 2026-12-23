package dev.dynasty.mod.gametest;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.Blueprint;
import dev.dynasty.terrain.Blueprints;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;

/** Looks for the small faults that spoil a good picture, in every building and in the land around them. */
public final class FlawGameTests {
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Every building by itself: nothing hangs in the air, everything stays put, and people can get to all of it. */
    @GameTest(maxTicks = 400)
    public void buildingsAreSound(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<String, List<String>> found = new TreeMap<>();
        int n = 0;
        for (Blueprint b : Blueprints.load("ostrane").all()) {
            BlockPos at = new BlockPos(2000 + 48 * n++, 3, 2000);
            var template = level.getServer().getStructureTemplateManager().get(Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, b.id())).orElseThrow();
            for (int x = -1; x <= b.width() >> 4 + 1; x++) {
                for (int z = -1; z <= b.depth() >> 4 + 1; z++) {
                    level.getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z);
                }
            }
            template.placeInWorld(level, at, at, new StructurePlaceSettings().setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).setKnownShape(true),
                    RandomSource.create(1), QUIET);
            Surveyor eye = new Surveyor(level, at.offset(-3, -1, -3), at.offset(b.width() + 2, b.height() + 2, b.depth() + 2));
            List<String> flaws = new ArrayList<>();
            List<Surveyor.Flaw> all = new ArrayList<>(eye.floating());
            all.addAll(eye.looseTimber());
            all.addAll(eye.restless());
            all.addAll(eye.halves());
            // Walls and towers are entered from each other; the settlements' test walks those.
            boolean entered = !b.function().equals("wall") && !b.function().equals("tower");
            if (entered) {
                List<BlockPos> outside = new ArrayList<>();
                for (int x = -1; x <= b.width(); x++) {
                    outside.add(at.offset(x, 1, b.depth()));
                }
                Set<BlockPos> walk = eye.walk(outside, Surveyor.STEP);
                all.addAll(eye.deadLadders(walk));
                for (Anchor a : b.anchors()) {
                    BlockPos p = at.offset(a.x(), a.y(), a.z());
                    if (!within(walk, p, a.kind())) {
                        all.add(new Surveyor.Flaw("out of reach", p, a.kind()));
                    }
                }
            }
            for (Surveyor.Flaw f : all) {
                flaws.add(new Surveyor.Flaw(f.kind(), f.pos().subtract(at), f.what()).toString());
            }
            if (!flaws.isEmpty()) {
                found.put(b.id(), flaws);
            }
        }
        report(helper, "buildings", found);
    }

    /** Whether somebody who has walked everywhere can use a place: lie down, sit or reach over from beside it, or stand in it. */
    private static boolean within(Set<BlockPos> walk, BlockPos p, String kind) {
        if (walk.contains(p)) {
            return true;
        }
        if (!Set.of("bed", "seat", "throne", "relic").contains(kind)) {
            return false;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int dy = -1; dy <= 1; dy++) {
                if (walk.contains(p.relative(d).above(dy))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The settlements where the story begins, as the world really builds them. */
    @GameTest(maxTicks = 6000)
    public void theHomelandIsSound(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        LandModel land = LiveLand.model();
        Map<String, List<String>> found = new TreeMap<>();
        for (var id : List.of(land.homeland().home(), land.homeland().town(), land.homeland().castle())) {
            SitePlan plan = land.plans().get(id.value());
            settlement(level, plan, found);
        }
        report(helper, "homeland", found);
    }

    private static void settlement(ServerLevel level, SitePlan plan, Map<String, List<String>> found) {
        SettlementSite site = plan.info().site();
        int reach = Math.min(plan.reach(), 76);
        BlockPos middle = new BlockPos(site.x(), site.groundY(), site.z());
        load(level, middle, reach + 32);
        Surveyor eye = new Surveyor(level, middle.offset(-reach, -14, -reach), middle.offset(reach, 46, reach));
        List<Surveyor.Flaw> all = new ArrayList<>(eye.floating());
        all.addAll(eye.looseTimber());
        all.addAll(eye.restless());
        List<BlockPos> start = new ArrayList<>();
        for (int a = 3; a < 9; a++) {
            start.add(middle.offset(a, 0, 0));
            start.add(middle.offset(-a, 0, 0));
        }
        Set<BlockPos> walk = eye.walk(start, Surveyor.JUMP);
        all.addAll(eye.deadLadders(walk));
        for (SitePlan.Piece p : plan.pieces()) {
            for (Anchor a : p.blueprint().anchors()) {
                Spot s = p.spot(a);
                BlockPos at = new BlockPos(s.x(), s.y(), s.z());
                if (!within(walk, at, a.kind())) {
                    all.add(new Surveyor.Flaw("out of reach", at, a.kind()));
                }
            }
        }
        for (Surveyor.Flaw f : all) {
            SitePlan.Piece in = plan.pieces().stream().filter(p -> f.pos().getX() >= p.x() && f.pos().getX() <= p.maxX() && f.pos().getZ() >= p.z()
                    && f.pos().getZ() <= p.maxZ()).findFirst().orElse(null);
            found.computeIfAbsent(site.type() + " " + (in == null ? "land" : in.blueprint().id()), k -> new ArrayList<>()).add(f.toString());
        }
    }

    private static void load(ServerLevel level, BlockPos middle, int reach) {
        for (int x = middle.getX() - reach >> 4; x <= middle.getX() + reach >> 4; x++) {
            for (int z = middle.getZ() - reach >> 4; z <= middle.getZ() + reach >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        // What the game does to a chunk before a player comes near it.
        for (int x = middle.getX() - reach + 16 >> 4; x <= middle.getX() + reach - 16 >> 4; x++) {
            for (int z = middle.getZ() - reach + 16 >> 4; z <= middle.getZ() + reach - 16 >> 4; z++) {
                level.getChunk(x, z).postProcessGeneration(level);
            }
        }
    }

    /** A patch of wild land for every kind of country there is. */
    @GameTest(maxTicks = 6000)
    public void theWildsAreSound(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        LandModel land = LiveLand.model();
        Map<String, List<BlockPos>> patches = new HashMap<>();
        int edge = land.map().settings().size() / 2 - 200;
        for (int x = -edge; x < edge; x += 176) {
            for (int z = -edge; z < edge; z += 176) {
                String kind = land.terrainAt(x, z).name();
                List<BlockPos> at = patches.computeIfAbsent(kind, k -> new ArrayList<>());
                if (at.size() < 2) {
                    at.add(new BlockPos(x, 0, z));
                }
            }
        }
        Map<String, List<String>> found = new TreeMap<>();
        patches.forEach((kind, places) -> {
            for (BlockPos p : places) {
                load(level, p, 72);
                int top = 0;
                int low = 400;
                for (int dx = -40; dx <= 40; dx += 4) {
                    for (int dz = -40; dz <= 40; dz += 4) {
                        int g = LiveLand.chunk(p.getX() + dx >> 4, p.getZ() + dz >> 4).ground(LiveLand.column(p.getX() + dx, p.getZ() + dz));
                        top = Math.max(top, g);
                        low = Math.min(low, g);
                    }
                }
                Surveyor eye = new Surveyor(level, new BlockPos(p.getX() - 40, low - 3, p.getZ() - 40), new BlockPos(p.getX() + 40, top + 45, p.getZ() + 40));
                List<Surveyor.Flaw> all = new ArrayList<>(eye.floating());
                all.addAll(eye.looseTimber());
                all.addAll(eye.restless());
                all.forEach(f -> found.computeIfAbsent(kind, k -> new ArrayList<>()).add(f.toString()));
            }
        });
        report(helper, "wilds", found);
    }

    private static void report(GameTestHelper helper, String name, Map<String, List<String>> found) {
        StringBuilder text = new StringBuilder();
        int sum = 0;
        for (var e : found.entrySet()) {
            text.append(e.getKey()).append('\n');
            e.getValue().forEach(f -> text.append("  ").append(f).append('\n'));
            sum += e.getValue().size();
        }
        try {
            Files.writeString(Path.of("flaws-" + name + ".txt"), text);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        helper.assertTrue(found.isEmpty(), sum + " flaws in " + name + ", see flaws-" + name + ".txt; first in " + (found.isEmpty() ? "" : found.keySet().iterator().next()
                + ": " + found.values().iterator().next().getFirst()));
        helper.succeed();
    }
}
