package dev.dynasty.mod.gametest;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.band.Camp;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.RoutineGoal;
import dev.dynasty.mod.stage.Grounds;
import dev.dynasty.mod.vault.Stones;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.Blueprint;
import dev.dynasty.terrain.Blueprints;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Vault;
import dev.dynasty.terrain.people.Resident;
import dev.dynasty.terrain.people.Stop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
            // Walls and towers are entered from each other, and passages are only lengths of wall and air; the settlements' test walks those.
            boolean entered = !Set.of("wall", "tower", "passage").contains(b.function());
            if (b.function().equals("passage")) {
                // The lamp hangs from a vault that is another piece.
                all.removeIf(f -> f.pos().getY() == at.getY() + b.height() - 1);
            }
            if (entered) {
                List<BlockPos> outside = new ArrayList<>();
                for (int x = -1; x <= b.width(); x++) {
                    outside.add(at.offset(x, 1, b.depth()));
                }
                if (Set.of("gaol", "undercroft", "stair").contains(b.function())) {
                    // These lie in the ground, and are entered from a door in the grass or from each other.
                    outside = List.of(at.offset(b.anchors().stream().filter(a -> Set.of("foot", "round").contains(a.kind())).findFirst().map(a -> new Vec3i(a.x(), a.y(), a.z())).orElseThrow()));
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
        if (!Set.of("bed", "seat", "throne", "relic", "box").contains(kind)) {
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

    /**
     * The settlements where the story begins, as the world really builds them; with {@code -Ddynasty.flaws.everywhere=true}
     * all there are.
     */
    @GameTest(maxTicks = 6000)
    public void theHomelandIsSound(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        LandModel land = LiveLand.model();
        Map<String, List<String>> found = new TreeMap<>();
        List<SitePlan> plans = Boolean.getBoolean("dynasty.flaws.everywhere")
                ? land.plans().stream().filter(p -> !p.info().ruined()).toList()
                : Stream.of(land.homeland().home(), land.homeland().town(), land.homeland().castle()).map(id -> land.plans().get(id.value())).toList();
        for (SitePlan plan : plans) {
            settlement(level, plan, found);
        }
        report(helper, "homeland", found);
    }

    /** Where quests lead: the vault under its mound, and the camps of outlaws. */
    @GameTest(maxTicks = 6000)
    public void questPlacesAreSound(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        LandModel land = LiveLand.model();
        Map<String, List<String>> found = new TreeMap<>();
        Vault vault = land.vault();
        BlockPos middle = new BlockPos(vault.x(), vault.y(), vault.z());
        load(level, middle, 112);
        Surveyor eye = new Surveyor(level, middle.offset(-92, -48, -92), middle.offset(92, 24, 92));
        List<Surveyor.Flaw> all = new ArrayList<>(eye.floating());
        all.addAll(eye.looseTimber());
        all.addAll(eye.restless());
        // Caves are as rough as nature made them.
        all.removeIf(f -> !vault.holds(f.pos().getX(), f.pos().getY(), f.pos().getZ())
                && f.pos().getY() < LiveLand.chunk(f.pos().getX() >> 4, f.pos().getZ() >> 4).ground(LiveLand.column(f.pos().getX(), f.pos().getZ())));
        Spot step = vault.spot("step");
        int[] dx = {0, 1, 0, -1};
        int[] dz = {-1, 0, 1, 0};
        // Its door is a riddle's to open, so the walk begins on both sides of it.
        BlockPos before = new BlockPos(step.x(), step.y(), step.z());
        Set<BlockPos> walk = eye.walk(List.of(before, before.offset(6 * dx[vault.turns()], 0, 6 * dz[vault.turns()])), Surveyor.JUMP);
        for (SitePlan.Piece p : vault.pieces()) {
            for (Anchor a : p.blueprint().anchors()) {
                Spot s = p.spot(a);
                BlockPos at = new BlockPos(s.x(), s.y(), s.z());
                if (Set.of("step", "odo", "tomeside", "return", "shrine").contains(a.kind()) || a.kind().startsWith("foe/")) {
                    // The water's guardians rise out of it, and the prelate stands under the bell.
                    if (BlockPos.betweenClosedStream(at.offset(-1, 0, -1), at.offset(1, 1, 1)).noneMatch(walk::contains)) {
                        all.add(new Surveyor.Flaw("out of reach", at, a.kind()));
                    }
                }
            }
        }
        all.forEach(f -> found.computeIfAbsent("vault", k -> new ArrayList<>()).add(f + " (from its middle " + f.pos().subtract(middle).toShortString()
                + ", turned " + vault.turns() + ")"));
        int camps = 0;
        for (int i = 0; i < land.map().pointsOfInterest().size() && camps < 8; i++) {
            PointOfInterest p = land.map().pointsOfInterest().get(i);
            if (p.kind() != PointOfInterest.Kind.BANDIT_HIDEOUT) {
                continue;
            }
            camps++;
            BlockPos at = new BlockPos(p.x(), LiveLand.chunk(p.x() >> 4, p.z() >> 4).ground(LiveLand.column(p.x(), p.z())), p.z());
            load(level, at, 64);
            BlockPos fire = Camp.build(level, at, RandomSource.create(i));
            Surveyor look = new Surveyor(level, at.offset(-24, -12, -24), at.offset(24, 40, 24));
            List<Surveyor.Flaw> here = new ArrayList<>(look.floating());
            here.addAll(look.looseTimber());
            here.addAll(look.restless());
            Set<BlockPos> round = look.walk(List.of(fire.north(), fire.south(), fire.east(), fire.west()), Surveyor.JUMP);
            if (round.stream().noneMatch(q -> q.closerThan(fire, 24) && !q.closerThan(fire, 18))) {
                here.add(new Surveyor.Flaw("shut in", fire, "camp"));
            }
            here.forEach(f -> found.computeIfAbsent("camp", k -> new ArrayList<>()).add(f + " (from the fire " + f.pos().subtract(fire).toShortString() + ")"));
        }
        for (int n = 1; n <= 3; n++) {
            BlockPos at = Grounds.stone(CampaignManager.campaign(), n);
            load(level, at, 64);
            at = Footing.ground(level, at.getX(), at.getZ());
            Stones.build(level, at, RandomSource.create(n));
            Surveyor look = new Surveyor(level, at.offset(-24, -12, -24), at.offset(24, 40, 24));
            List<Surveyor.Flaw> here = new ArrayList<>(look.floating());
            here.addAll(look.looseTimber());
            here.addAll(look.restless());
            BlockPos bowl = at;
            Set<BlockPos> round = look.walk(List.of(at.north(2), at.south(2), at.east(2), at.west(2)), Surveyor.JUMP);
            if (round.stream().noneMatch(q -> q.closerThan(bowl, 24) && !q.closerThan(bowl, 18))) {
                here.add(new Surveyor.Flaw("shut in", at, "stone"));
            }
            here.forEach(f -> found.computeIfAbsent("stone", k -> new ArrayList<>()).add(f + " (from the bowl " + f.pos().subtract(bowl).toShortString() + ")"));
        }
        report(helper, "quests", found);
    }

    /** A guard who has ended up in the moat climbs out and walks back to their post, before they would be put there. */
    @GameTest(maxTicks = 150)
    public void aGuardGetsOutOfTheMoat(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        SitePlan plan = LiveLand.model().plans().stream().filter(p -> !p.info().ruined() && p.info().site().type() == SettlementType.CASTLE && isMoated(p)).findFirst().orElse(null);
        if (plan == null && System.getProperty("dynasty.seed") != null) {
            // The usual world has one; not every other world does.
            helper.succeed();
            return;
        }
        helper.assertTrue(plan != null, "no castle of this world has a moat");
        Stop post = CampaignManager.campaign().folk(plan).stream().filter(r -> r.role().equals("guard")).findFirst().orElseThrow().work().getFirst();
        BlockPos at = new BlockPos(post.spot().x(), post.spot().y(), post.spot().z());
        load(level, at, 48);
        helper.assertTrue(level.getFluidState(at).isEmpty() && new Surveyor(level, at.offset(-2, -2, -2), at.offset(2, 3, 2)).standable(at), "nobody can stand at " + at);
        BlockPos water = BlockPos.betweenClosedStream(at.offset(-5, -3, -5), at.offset(5, 0, 5)).map(BlockPos::immutable).filter(q -> level.getFluidState(q).is(FluidTags.WATER) && Math.hypot(q.getX() - at.getX(), q.getZ() - at.getZ()) >= 3)
                .min(Comparator.comparingDouble(q -> q.distSqr(at))).orElseThrow();
        ChunkPos middle = ChunkPos.containing(at);
        force(level, middle, true);
        // In the mountains the moat is frozen over, and nobody falls through ice.
        BlockPos.betweenClosed(water.offset(-4, 0, -4), water.offset(4, 3, 4)).forEach(q -> {
            if (level.getBlockState(q).is(Blocks.ICE)) {
                level.setBlock(q, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        });
        HumanoidNpc guard = DynastyEntities.person("guard").create(level, EntitySpawnReason.EVENT);
        guard.snapTo(water.getX() + 0.5, water.getY() - 1, water.getZ() + 0.5, 0, 0);
        guard.give(Purpose.NONE, new RoutineGoal(guard, () -> post));
        helper.assertTrue(level.addFreshEntity(guard), "the guard did not come");
        helper.runAfterDelay(20, () -> helper.succeedWhen(() -> {
            helper.assertTrue(!guard.isInWater() && guard.onGround() && guard.position().distanceTo(Footing.on(level, post.spot())) < 1,
                    "after " + guard.tickCount + " ticks the guard is at " + guard.position() + (guard.isInWater() ? " in the water" : "") + ", not at " + at);
            guard.discard();
            force(level, middle, false);
        }));
    }

    private static boolean isMoated(SitePlan plan) {
        for (byte b : plan.cover()) {
            if (b == Ground.MOAT.ordinal()) {
                return true;
            }
        }
        return false;
    }

    private static void force(ServerLevel level, ChunkPos c, boolean on) {
        for (int i = 0; i < 25; i++) {
            level.setChunkForced(c.x() + i % 5 - 2, c.z() + i / 5 - 2, on);
        }
    }

    /** What is left of settlements that died. */
    @GameTest(maxTicks = 6000)
    public void ruinsAreSound(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Map<String, List<String>> found = new TreeMap<>();
        LiveLand.model().plans().stream().filter(p -> p.info().ruined()).limit(3).forEach(plan -> {
            SettlementSite site = plan.info().site();
            BlockPos middle = new BlockPos(site.x(), site.groundY(), site.z());
            int reach = Math.min(plan.reach(), 104);
            load(level, middle, reach + 32);
            Surveyor eye = new Surveyor(level, middle.offset(-reach, -14, -reach), middle.offset(reach, 30, reach));
            List<Surveyor.Flaw> all = new ArrayList<>(eye.floating());
            all.addAll(eye.looseTimber());
            all.addAll(eye.restless());
            all.forEach(f -> found.computeIfAbsent("RUIN " + where(plan, f.pos()), k -> new ArrayList<>()).add(f.toString()));
        });
        report(helper, "ruins", found);
    }

    private static String where(SitePlan plan, BlockPos at) {
        return plan.info().site().type() + " " + plan.pieces().stream().filter(p -> at.getX() >= p.x() && at.getX() <= p.maxX() && at.getZ() >= p.z()
                && at.getZ() <= p.maxZ()).map(p -> p.blueprint().id()).findFirst().orElse("land");
    }

    private static void settlement(ServerLevel level, SitePlan plan, Map<String, List<String>> found) {
        SettlementSite site = plan.info().site();
        int reach = Math.min(plan.reach(), 104);
        BlockPos middle = new BlockPos(site.x(), site.groundY(), site.z());
        load(level, middle, reach + 32);
        // The spire of a keep on its mound is some eighty blocks above the land.
        Surveyor eye = new Surveyor(level, middle.offset(-reach, -14, -reach), middle.offset(reach, site.type() == SettlementType.CASTLE ? 90 : 46, reach));
        List<Surveyor.Flaw> all = new ArrayList<>(eye.floating());
        // Caves are as rough as nature made them.
        all.removeIf(f -> f.pos().getY() < LiveLand.chunk(f.pos().getX() >> 4, f.pos().getZ() >> 4).ground(LiveLand.column(f.pos().getX(), f.pos().getZ())) - 4);
        all.addAll(eye.looseTimber());
        all.addAll(eye.restless());
        List<BlockPos> start = new ArrayList<>();
        for (int a = 3; a < 9; a++) {
            start.add(middle.offset(a, 0, 0));
            start.add(middle.offset(-a, 0, 0));
        }
        Set<BlockPos> walk = eye.walk(start, Surveyor.JUMP);
        all.addAll(eye.deadLadders(walk));
        for (SitePlan.Piece p : Stream.concat(plan.pieces().stream(), plan.below().stream()).toList()) {
            for (Anchor a : p.blueprint().anchors()) {
                Spot s = p.spot(a);
                BlockPos at = new BlockPos(s.x(), s.y(), s.z());
                if (!within(walk, at, a.kind())) {
                    all.add(new Surveyor.Flaw("out of reach", at, a.kind()));
                }
            }
        }
        // Nobody may stand in a wall, in a fence or on nothing.
        Set<Stop> stops = new HashSet<>();
        for (Resident r : CampaignManager.campaign().folk(plan)) {
            stops.addAll(r.work());
            stops.addAll(r.leisure());
            stops.add(r.hearth());
        }
        for (Stop s : stops) {
            BlockPos at = new BlockPos(s.spot().x(), s.spot().y(), s.spot().z());
            if (s.rest() == Stop.Rest.STAND && at.closerThan(middle, reach) && !eye.standable(at)) {
                all.add(new Surveyor.Flaw("no room to stand", at, s.clip() + " " + level.getBlockState(at).getBlock() + " on " + level.getBlockState(at.below()).getBlock()));
            }
        }
        for (Surveyor.Flaw f : all) {
            found.computeIfAbsent(where(plan, f.pos()), k -> new ArrayList<>()).add(f.toString());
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
