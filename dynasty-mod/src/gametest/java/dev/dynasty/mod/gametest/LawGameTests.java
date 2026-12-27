package dev.dynasty.mod.gametest;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.crime.ArrestGoal;
import dev.dynasty.mod.crime.Stores;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.people.Townsfolk.Neighbour;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Thieves are caught, wherever they run or climb, and nobody's place stays empty for good. */
public final class LawGameTests {
    private static final int SIGHT = 8;
    /** Blocks per tick of a player who runs. */
    private static final double SPRINT = 0.28;

    /** Somebody with sticky fingers, in one place among its people. */
    private static final class Thief {
        final GameTestHelper helper;
        final ServerLevel level = CampaignManager.campaign().level();
        final Swordsman body;
        final Hero hero;
        final SitePlan plan;
        /** What goes on just now; Minecraft does not like it if a test finds more to do while it is at it. */
        final List<Runnable> doing = new ArrayList<>();
        private int waited;

        Thief(GameTestHelper helper, SitePlan plan, long seed) {
            this.helper = helper;
            this.plan = plan;
            body = new Swordsman(level, Vec3.ZERO, "arming_sword", null, seed);
            level.getServer().getPlayerList().setViewDistance(SIGHT);
            level.getServer().getPlayerList().setSimulationDistance(SIGHT);
            hero = Heroes.of(body.player);
            hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
            land();
            put(plan.info().site().x() + 4, plan.info().site().z() + 4);
            helper.onEachTick(() -> List.copyOf(doing).forEach(Runnable::run));
        }

        /** The test world is a plain; the place gets the ground it was planned on, though no houses. */
        private void land() {
            int r = plan.reach() + 24;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    BlockPos top = Footing.guess(plan.info().site().x() + x, plan.info().site().z() + z).below();
                    level.setBlock(top, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(top.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }

        void put(int x, int z) {
            at(Vec3.atBottomCenterOf(Footing.ground(level, x, z)));
        }

        void at(Vec3 to) {
            body.player.teleportTo(level, to.x, to.y, to.z, Set.of(), body.player.getYRot(), 0, true);
        }

        /** Does things tick by tick, once the land is there. */
        void run(String what, int ticks, BooleanSupplier done, Runnable then) {
            int[] left = {ticks};
            boolean[] over = {false};
            doing.add(() -> {
                if (over[0]) {
                    return;
                }
                level.getChunkSource().move(body.player);
                if (!level.isPositionEntityTicking(body.player.blockPosition())) {
                    LockSupport.parkNanos(2_000_000);
                    helper.assertTrue(waited++ < 20000, "the land does not load");
                    return;
                }
                if (done.getAsBoolean()) {
                    over[0] = true;
                    DynastyMod.LOG.info("Law: {} after {} ticks", what, ticks - left[0]);
                    then.run();
                    return;
                }
                helper.assertTrue(left[0]-- > 0, "never came to pass: " + what);
            });
        }

        List<HumanoidNpc> guards() {
            return level.getEntitiesOfClass(HumanoidNpc.class, body.player.getBoundingBox().inflate(160),
                    n -> n.isAlive() && n.purpose() instanceof Neighbour b && b.isGuard() && b.home() == plan);
        }

        boolean caught() {
            return guards().stream().anyMatch(g -> g.partner() == body.player);
        }

        /** Takes something under the nose of a guard. */
        boolean steal() {
            for (HumanoidNpc guard : guards()) {
                Vec3 look = Vec3.directionFromRotation(0, guard.getYHeadRot());
                put((int) Math.floor(guard.getX() + look.x * 3), (int) Math.floor(guard.getZ() + look.z * 3));
                Map<String, Integer> loot = Map.of("dynasty:silver_cup", 1);
                if (Law.sees(guard, body.player) && Law.taken(body.player, new Stores.Store(Stores.Owner.TOWN, plan, -1, "home"), loot, loot)) {
                    return true;
                }
            }
            return false;
        }

        void leave() {
            body.leave();
        }
    }

    /** A place no story needs, and for every test another one. */
    private static SitePlan place(SettlementType type, int n) {
        Campaign c = CampaignManager.campaign();
        return c.land().plans().stream().filter(p -> !p.info().ruined() && p.info().site().type() == type && !p.info().site().id().equals(c.homeland().home())
                && !p.info().site().id().equals(c.homeland().town())).skip(n).findFirst().orElseThrow();
    }

    /** Nobody outruns the guards on foot: whoever sprints away is stopped and spoken to. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:followers")
    public void guardsCatchWhoRuns(GameTestHelper helper) {
        ContinentGameTests.level(helper, "continent");
        Thief t = new Thief(helper, place(SettlementType.VILLAGE, 0), 1);
        t.run("a guard sees a thief", 900, t::steal, () -> {
            Vec3 from = t.body.player.position();
            Vec3 middle = new Vec3(t.plan.info().site().x(), 0, t.plan.info().site().z());
            Vec3 way = middle.subtract(from).multiply(1, 0, 1).normalize();
            double[] gone = {4};
            int[] back = {1};
            t.run("somebody who runs is caught", 900, () -> t.caught(), () -> {
                t.leave();
                helper.succeed();
            });
            t.doing.add(() -> {
                if (!t.caught() && t.body.player.isAlive() && !t.body.player.isRemoved()) {
                    // Across the village and back, for as long as it takes.
                    gone[0] += SPRINT * back[0];
                    if (gone[0] > 90 || gone[0] < 0) {
                        back[0] = -back[0];
                    }
                    t.put((int) Math.floor(from.x + way.x * gone[0]), (int) Math.floor(from.z + way.z * gone[0]));
                }
            });
        });
    }

    /** Whoever has paid is left alone, by every guard: Minecraft asks half of them on even ticks only and the other half on odd ones. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:followers")
    public void guardsLetGoOfWhoHasPaid(GameTestHelper helper) {
        ContinentGameTests.level(helper, "continent");
        Thief t = new Thief(helper, place(SettlementType.VILLAGE, 2), 4);
        t.run("a guard sees a thief", 900, t::steal, () -> {
            HumanoidNpc guard = t.guards().stream().filter(g -> Law.wanted(g) != null).findFirst().orElseThrow();
            List<ArrestGoal> after = List.of(new ArrestGoal(guard), new ArrestGoal(guard));
            helper.assertTrue(after.stream().allMatch(ArrestGoal::canUse), "a guard does not go after a thief");
            t.hero.perform(Deed.parse("pardon"));
            int now = guard.tickCount;
            for (int odd = 0; odd < 2; odd++) {
                boolean on = true;
                for (int i = 0; i < 20 && on; i++) {
                    guard.tickCount = 1000 + 2 * i + odd;
                    on = after.get(odd).canContinueToUse();
                }
                helper.assertTrue(!on, "a guard asked on " + (odd == 0 ? "even" : "odd") + " ticks never lets go");
            }
            guard.tickCount = now;
            t.leave();
            helper.succeed();
        });
    }

    /** Whoever leaves the world between the last coin of the fine and the opening of the door is let out when they come back. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:followers")
    public void nobodySitsForAFineThatIsPaid(GameTestHelper helper) {
        ContinentGameTests.level(helper, "continent");
        Thief t = new Thief(helper, place(SettlementType.VILLAGE, 2), 6);
        t.run("a guard sees a thief", 900, t::steal, () -> {
            t.hero.perform(Deed.parse("jail"));
            t.run("the thief is locked up", 200, () -> t.hero.saga().rap().isLocked(), () -> {
                // Paid, and what was to come next is forgotten with everything else that is not saved.
                t.hero.saga().rap().clear(t.hero.saga().rap().by());
                t.run("the door opens", 100, () -> !t.hero.saga().rap().isLocked(), () -> {
                    t.leave();
                    helper.succeed();
                });
            });
        });
    }

    /** A pillar is no way out: first a word, then swords, then the horn and arrows. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:followers")
    public void archersComeForWhoClimbs(GameTestHelper helper) {
        ContinentGameTests.level(helper, "continent");
        Thief t = new Thief(helper, place(SettlementType.TOWN, 0), 2);
        t.run("a guard sees a thief", 900, t::steal, () -> {
            BlockPos foot = Footing.ground(t.level, (int) Math.floor(t.body.player.getX()), (int) Math.floor(t.body.player.getZ()));
            for (int y = 0; y < 7; y++) {
                t.level.setBlockAndUpdate(foot.above(y), Blocks.COBBLESTONE.defaultBlockState());
            }
            t.at(Vec3.atBottomCenterOf(foot.above(7)));
            t.run("the swords are out", 800, () -> Law.isFighting(t.body.player, t.plan), () ->
                    t.run("an arrow hits", 800, () -> t.body.player.getHealth() < t.body.player.getMaxHealth(), () -> {
                        List<HumanoidNpc> archers = t.level.getEntitiesOfClass(HumanoidNpc.class, t.body.player.getBoundingBox().inflate(60),
                                n -> n.isEnemy(t.body.player) && !(n.purpose() instanceof Neighbour));
                        helper.assertTrue(archers.size() >= 2, "only " + archers.size() + " archers");
                        // Paid for, and nobody holds a bow any longer.
                        t.hero.perform(Deed.parse("pardon"));
                        t.run("the archers go home", 1200, () -> archers.stream().allMatch(HumanoidNpc::isRemoved), () -> {
                            t.leave();
                            helper.succeed();
                        });
                    }));
        });
    }

    /** Somebody else stands at a dead guard's post before the day is over, and in a dead villager's house a day later. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:followers")
    public void theDeadAreReplaced(GameTestHelper helper) {
        ContinentGameTests.level(helper, "continent");
        Campaign c = CampaignManager.campaign();
        Thief t = new Thief(helper, place(SettlementType.VILLAGE, 1), 3);
        SettlementId id = t.plan.info().site().id();
        int guard = c.folk(t.plan).stream().filter(r -> r.role().equals("guard")).findFirst().orElseThrow().slot();
        int farmer = c.folk(t.plan).stream().filter(r -> r.role().equals("commoner")).findFirst().orElseThrow().slot();
        t.run("both are there", 900, () -> alive(id, guard) && alive(id, farmer), () -> {
            String before = Townsfolk.find(id, guard).getName().getString();
            for (int slot : new int[] {guard, farmer}) {
                HumanoidNpc who = Townsfolk.find(id, slot);
                who.hurtServer(t.level, t.level.damageSources().generic(), 1000);
                helper.assertTrue(!who.isAlive(), "somebody would not die");
            }
            // Nobody watches: the player looks at the sky from the edge of the place.
            t.put(t.plan.info().site().x() + t.plan.reach() + 4, t.plan.info().site().z());
            t.body.player.setXRot(-90);
            int[] wait = {0};
            t.run("a while passes", 200, () -> wait[0]++ > 120, () -> {
                helper.assertTrue(!alive(id, guard) && !alive(id, farmer), "the dead are back at once");
                pass(t.level, 11);
                t.run("a new guard is there", 400, () -> alive(id, guard), () -> {
                    helper.assertTrue(!Townsfolk.find(id, guard).getName().getString().equals(before), "the same " + before + " again");
                    helper.assertTrue(!alive(id, farmer), "the farmer is back too soon");
                    pass(t.level, 20);
                    t.run("a new farmer is there", 400, () -> alive(id, farmer), () -> {
                        t.leave();
                        helper.succeed();
                    });
                });
            });
        });
    }

    private static boolean alive(SettlementId home, int slot) {
        HumanoidNpc n = Townsfolk.find(home, slot);
        return n != null && n.isAlive();
    }

    private static void pass(ServerLevel level, int hours) {
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "time add " + hours * 1000);
    }
}
