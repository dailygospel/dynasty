package dev.dynasty.mod.stage;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.gametest.ContinentGameTests;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Scenes;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.people.Resident;
import dev.dynasty.terrain.people.Stop;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What the stories of the peoples need of the world. */
public final class SceneGameTests {
    private static final int ROOM = 14;

    /** Every place of the stories of those who live in this land (the one of the tests is small) is somewhere, has a name, and no two stories share one. */
    @GameTest(maxTicks = 400, environment = "dynasty-gametest:alone")
    public void everyPlaceIsSomewhere(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        Map<String, String> names = Scenery.names(c);
        List<String> wrong = new ArrayList<>();
        Map<String, String> taken = new HashMap<>();
        int all = 0;
        for (Scenes.Place p : Campaign.rules().scenes().places().values()) {
            if (!isHome(c, p)) {
                if (Scenery.has(c, p.id())) {
                    wrong.add(p.id() + " is in a land without its people");
                }
                continue;
            }
            all++;
            Vec3 at = Scenery.has(c, p.id()) ? Scenery.where(c, p.id()) : null;
            if (at == null) {
                wrong.add(p.id() + " is nowhere");
                continue;
            }
            if (p.kind() == Scenes.Kind.INDOORS && !Scenery.hasRoom(c, p)) {
                wrong.add(p.id() + " has none of " + p.spots() + " in " + names.get(p.id()));
            }
            if (names.getOrDefault(p.id(), "").isBlank()) {
                wrong.add(p.id() + " has no name");
            }
            String other = taken.put(BlockPos.containing(at).toShortString(), p.id());
            if (other != null) {
                wrong.add(p.id() + " is where " + other + " is");
            }
        }
        for (Scenes.Fight f : Campaign.rules().scenes().fights().values()) {
            if (isHome(c, Campaign.rules().scenes().place(f.at())) && Scenery.where(c, f.id()) == null) {
                wrong.add("nobody can fight for " + f.id());
            }
        }
        helper.assertTrue(all > 10 && wrong.isEmpty(), all + " places: " + String.join("; ", wrong));
        helper.succeed();
    }

    /** Everything that lies somewhere in a story and everything it hands out is something, and everybody in it can stand there. */
    @GameTest(maxTicks = 400, environment = "dynasty-gametest:alone")
    public void everyPropAndPlayerExists(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        List<String> wrong = new ArrayList<>();
        Vec3 at = Vec3.atBottomCenterOf(Footing.ground(c.level(), 40, 40));
        for (Scenes.Part p : Campaign.rules().scenes().parts().values()) {
            try {
                Entity e = p.role().isEmpty() ? Cast.thing(c, at, p.item(), p.talk()) : Cast.stand(c, p.role(), p.name(), at, 0);
                if (p.role().isEmpty() && Cast.prop(p.item()).isEmpty()) {
                    wrong.add(p.id() + " is nothing: " + p.item());
                }
                e.discard();
            } catch (RuntimeException e) {
                wrong.add(p.id() + ": " + e);
            }
            if (!Campaign.rules().dialogues().containsKey(p.talk())) {
                wrong.add(p.id() + " has nothing to say, there is no " + p.talk());
            }
        }
        for (Scenes.Fight f : Campaign.rules().scenes().fights().values()) {
            for (Scenes.Comer who : java.util.stream.Stream.concat(f.waves().stream().flatMap(w -> w.who().stream()), f.beside().stream()).toList()) {
                try {
                    Cast.stand(c, who.role(), who.name(), at, 0).discard();
                } catch (RuntimeException e) {
                    wrong.add(f.id() + ": " + e);
                }
            }
        }
        List<Deed> deeds = new ArrayList<>();
        Campaign.rules().dialogues().values().forEach(d -> d.nodes().values().forEach(n -> {
            deeds.addAll(n.deeds());
            n.choices().forEach(x -> deeds.addAll(x.deeds()));
        }));
        Campaign.rules().quests().values().forEach(q -> {
            deeds.addAll(q.reward());
            q.stages().forEach(s -> deeds.addAll(s.after()));
        });
        deeds.stream().filter(d -> d.verb().equals("give")).filter(d -> Cast.prop(d.args().getFirst()).isEmpty()).forEach(d -> wrong.add("nothing to give: " + d));
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    /** A penny beside an anvil does not lie in the furnace. */
    @GameTest(environment = "dynasty-gametest:alone")
    public void whatLiesInARoomCanBeSeen(GameTestHelper helper) {
        BlockPos floor = helper.absolutePos(new BlockPos(3, 1, 3));
        BlockPos.betweenClosedStream(floor.offset(-2, 0, -2), floor.offset(2, 0, 2)).forEach(b -> helper.getLevel().setBlockAndUpdate(b, Blocks.STONE.defaultBlockState()));
        helper.getLevel().setBlockAndUpdate(floor.above(), Blocks.BLAST_FURNACE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(floor.above().east(), Blocks.BLAST_FURNACE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(floor.above().west(), Blocks.BLAST_FURNACE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(floor.above().north(), Blocks.BLAST_FURNACE.defaultBlockState());
        Vec3 at = Scenery.clear(CampaignManager.campaign(), Vec3.atBottomCenterOf(floor.above()), Set.of());
        helper.assertTrue(BlockPos.containing(at).equals(floor.above().south()), "it lies at " + at);
        Vec3 there = Scenery.clear(CampaignManager.campaign(), at, Set.of());
        helper.assertTrue(there.equals(at), "moved without need to " + there);
        Vec3 beside = Scenery.clear(CampaignManager.campaign(), at, Set.of(floor.above().south()));
        helper.assertFalse(beside.equals(at), "it lies under somebody's boots");
        helper.succeed();
    }

    /** Whoever works or sits where a story needs somebody goes elsewhere, and comes back once the place is free. */
    @GameTest(environment = "dynasty-gametest:alone")
    public void nobodyStandsInSomebodyElse(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        SitePlan plan = c.plan(c.homeland().town());
        for (Resident r : c.folk(plan)) {
            if (r.rhythm() == Resident.Rhythm.FIXTURE) {
                // They are always in the same place, and no story asks for it.
                List<BlockPos> asked = Campaign.rules().scenes().parts().values().stream().filter(p -> !p.role().isEmpty() && p.right() == 0 && p.back() == 0).map(p -> Campaign.rules().scenes().place(p.at()))
                        .filter(p -> isHome(c, p) && p.kind() == Scenes.Kind.INDOORS).map(p -> BlockPos.containing(Scenery.where(c, p.id()))).toList();
                helper.assertTrue(asked.size() > 3, "only " + asked.size() + " places");
                c.sim().state().settlements().values().stream().filter(s -> !s.ruined()).map(s -> c.folk(c.plan(s.id()))).flatMap(List::stream).filter(f -> f.rhythm() == r.rhythm()).map(f -> f.work().getFirst().spot())
                        .forEach(s -> helper.assertFalse(asked.contains(new BlockPos(s.x(), s.y(), s.z())), "a story takes the place of a " + r.role()));
                continue;
            }
            Stop before = Townsfolk.whereabouts(c, plan, r);
            Entity guest = Cast.person(c, "commoner", "Guest", new Sparring(), before.spot(), "", Stop.Rest.STAND);
            Stop now = Townsfolk.whereabouts(c, plan, r);
            guest.discard();
            helper.assertFalse(now.spot().equals(before.spot()), r + " stays at " + before);
            helper.assertTrue(Townsfolk.whereabouts(c, plan, r).equals(before), r + " does not come back");
        }
        helper.succeed();
    }

    /** Whether the people a place belongs to live in this land. */
    private static boolean isHome(Campaign c, Scenes.Place p) {
        Scenes.Place of = p;
        while (!of.near().isEmpty()) {
            of = Campaign.rules().scenes().places().get(of.near());
        }
        String culture = of.culture();
        return c.sim().state().settlements().values().stream().anyMatch(s -> !s.ruined() && s.culture().path().equals(culture));
    }

    /** Whatever stands in the open can be built on real ground, and one can still stand in the middle of it. */
    @GameTest(maxTicks = 2000, environment = "dynasty-gametest:alone")
    public void everySetCanBeBuilt(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Campaign c = CampaignManager.campaign();
        SettlementSite home = c.sim().map().site(c.homeland().home());
        List<String> wrong = new ArrayList<>();
        int n = 0;
        TreeSet<String> sets = new TreeSet<>();
        Campaign.rules().scenes().places().values().stream().filter(p -> p.kind() == Scenes.Kind.OPEN).forEach(p -> sets.add(p.set()));
        for (String kind : sets) {
            BlockPos at = null;
            for (int r = 180; at == null; r += 40) {
                double a = 0.9 * n;
                BlockPos b = new BlockPos((int) (home.x() + r * Math.cos(a)), 0, (int) (home.z() + r * Math.sin(a)));
                level.getChunk(b);
                BlockPos g = Footing.ground(level, b.getX(), b.getZ());
                at = c.planAt(b, 30) == null && level.getFluidState(g.below()).isEmpty() ? g : null;
            }
            n++;
            for (int dx = -ROOM; dx <= ROOM; dx += 7) {
                for (int dz = -ROOM; dz <= ROOM; dz += 7) {
                    level.getChunk(at.offset(dx, 0, dz));
                }
            }
            Map<BlockPos, BlockState> before = new HashMap<>();
            BlockPos.betweenClosed(at.offset(-ROOM, -4, -ROOM), at.offset(ROOM, 10, ROOM)).forEach(b -> before.put(b.immutable(), level.getBlockState(b)));
            Sets.build(level, at, kind);
            long laid = before.entrySet().stream().filter(e -> level.getBlockState(e.getKey()) != e.getValue() && !level.getBlockState(e.getKey()).isAir()).count();
            if (laid < 12) {
                wrong.add("a " + kind + " has only " + laid + " blocks");
            }
            if (kind.equals("beacon")) {
                int cold = fires(level, before);
                Sets.kindle(level, at);
                int lit = fires(level, before);
                Sets.douse(level, at);
                if (cold != 0 || lit == 0 || fires(level, before) != 0) {
                    wrong.add("a beacon burns with " + cold + " fires before, " + lit + " when lit and " + fires(level, before) + " after");
                }
            }
        }
        helper.assertTrue(sets.size() >= 7 && wrong.isEmpty(), sets + ": " + String.join("; ", wrong));
        helper.succeed();
    }

    private static int fires(ServerLevel level, Map<BlockPos, BlockState> around) {
        int out = 0;
        for (BlockPos b : around.keySet()) {
            BlockState s = level.getBlockState(b);
            out += s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE) || s.hasProperty(CampfireBlock.LIT) && s.getValue(CampfireBlock.LIT) && s.getBlock() instanceof CampfireBlock ? 1 : 0;
        }
        return out;
    }
}
