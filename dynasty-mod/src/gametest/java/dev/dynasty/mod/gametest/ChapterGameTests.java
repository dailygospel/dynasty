package dev.dynasty.mod.gametest;

import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.Grade;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.band.Raid;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Grounds;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Homeland;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the fights of the first chapters from beginning to end with a player who really swings a sword, on the flat ground
 * of the test server: Hob's lesson, the grain thieves, the raid and the three watch-stones.
 */
public final class ChapterGameTests {
    /** Share of health at which the player drinks a tonic. */
    private static final float HURT = 0.4F;
    /** Chunks around a player in which life goes on. */
    private static final int SIGHT = 8;

    private static final class Player {
        final ServerLevel level;
        final Swordsman body;
        final Hero hero;
        final GameTestHelper helper;
        /** What goes on just now; Minecraft does not like it if a test finds more to do while it is at it. */
        final List<BooleanSupplier> doing = new ArrayList<>();
        int tonics;

        Player(GameTestHelper helper, ServerLevel level, long seed) {
            this.helper = helper;
            this.level = level;
            body = new Swordsman(level, new Vec3(0, 0, 0), "arming_sword", "round_shield", seed);
            // A test server lets nothing move beyond the chunk somebody stands in.
            level.getServer().getPlayerList().setViewDistance(SIGHT);
            level.getServer().getPlayerList().setSimulationDistance(SIGHT);
            hero = Heroes.of(body.player);
            hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
            helper.onEachTick(() -> List.copyOf(doing).forEach(d -> {
                if (d.getAsBoolean()) {
                    doing.remove(d);
                }
            }));
        }

        /** Does something every tick until something else is so, then goes on. */
        void until(String what, int ticks, BooleanSupplier done, Runnable each, Runnable then) {
            int[] left = {ticks};
            doing.add(() -> {
                level.getChunkSource().move(body.player);
                if (!level.isPositionEntityTicking(body.player.blockPosition())) {
                    // Tests run much faster than chunks load.
                    java.util.concurrent.locks.LockSupport.parkNanos(2_000_000);
                    return false;
                }
                if (done.getAsBoolean()) {
                    DynastyMod.LOG.info("Chapters: {} after {} ticks", what, ticks - left[0]);
                    then.run();
                    return true;
                }
                helper.assertTrue(left[0]-- > 0, "never came to pass: " + what);
                each.run();
                return false;
            });
        }

        void later(int ticks, Runnable then) {
            int[] left = {ticks};
            until("a moment", ticks + 1, () -> left[0]-- <= 0, () -> { }, then);
        }

        void put(int x, int z) {
            BlockPos p = Footing.ground(level, x, z);
            body.player.teleportTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
        }

        void deeds(String... all) {
            for (String d : all) {
                hero.perform(Deed.parse(d));
            }
        }

        List<HumanoidNpc> people(Predicate<HumanoidNpc> which) {
            return level.getEntitiesOfClass(HumanoidNpc.class, body.player.getBoundingBox().inflate(120), n -> n.isAlive() && which.test(n));
        }

        void fight() {
            if (body.player.getHealth() < body.player.getMaxHealth() * HURT) {
                body.player.setHealth(body.player.getMaxHealth());
                tonics++;
            }
            body.fight(people(n -> n.isEnemy(body.player)), Swordsman.Habit.SKILLED);
            fall();
        }

        /** Nobody at the keyboard means nobody who tells the server about gravity either. */
        void fall() {
            body.player.move(MoverType.SELF, new Vec3(0, -0.5, 0));
            body.player.setDeltaMovement(Vec3.ZERO);
        }

        double at(String quest) {
            return hero.value("quest:" + quest);
        }
    }

    /** Hob's lesson ends once he has seen everything, and three thieves can be beaten by somebody who listened. */
    @GameTest(maxTicks = 9000, environment = "dynasty-gametest:alone")
    public void theFirstChapterCanBePlayed(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        Player p = new Player(helper, c.level(), 5);
        p.deeds("start arrival", "event tell:hob");
        BlockPos green = Grounds.green(c);
        p.put(green.getX() + 3, green.getZ());
        Predicate<HumanoidNpc> hob = n -> n.role().id().equals("hob");
        p.until("Hob is there", 400, () -> !p.people(hob).isEmpty(), () -> { }, () -> {
            HumanoidNpc teacher = p.people(hob).getFirst();
            helper.assertTrue(!teacher.mayBeStruck(p.body.player), "Hob can be struck before he has agreed to it");
            p.until("Hob has seen enough", 5000, () -> p.at("arrival") == 3, () -> {
                if (teacher.isOpen()) {
                    p.put(green.getX() + 3, green.getZ());
                    teacher.purpose().provoked(teacher, p.body.player);
                }
                p.body.fight(List.of(teacher), Swordsman.Habit.SKILLED);
                p.fall();
            }, () -> p.later(5, () -> {
                helper.assertTrue(teacher.isOpen() && !teacher.mayBeStruck(p.body.player), "Hob does not stop when the lesson is over");
                thieves(helper, c, p);
            }));
        });
    }

    private void thieves(GameTestHelper helper, Campaign c, Player p) {
        p.deeds("event take:coat", "give dynasty:padded_armour 1", "give dynasty:padded_helmet 1");
        p.body.player.setHealth(p.body.player.getMaxHealth());
        BlockPos camp = Grounds.thieves(c);
        p.put(camp.getX() + 20, camp.getZ());
        p.until("the thieves are beaten", 5000, () -> p.at("arrival") == 5, p::fight, () -> {
            DynastyMod.LOG.info("Chapters: the thieves cost {} tonics", p.tonics);
            helper.assertTrue(p.tonics <= 3, "three thieves cost a careful beginner " + p.tonics + " tonics");
            p.until("the grain is there", 200, () -> !p.level.getEntitiesOfClass(Keepsake.class, p.body.player.getBoundingBox().inflate(60), k -> k.topic().equals("grain")).isEmpty(),
                    () -> { }, () -> {
                        p.deeds("event take:grain", "event tell:grain", "event forge:fine");
                        helper.assertTrue(p.hero.value("done:arrival") == 1, "the first chapter does not end");
                        p.body.leave();
                        helper.succeed();
                    });
        });
    }

    /** Three waves, and Red Hamo with the last; whoever is beaten may try again. */
    @GameTest(maxTicks = 16000, environment = "dynasty-gametest:alone")
    public void aVillageCanBeHeld(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        Homeland h = c.homeland();
        SettlementSite s = c.sim().map().site(h.neighbour());
        Player p = new Player(helper, c.level(), 11);
        p.deeds("give dynasty:leather_armour 1", "give dynasty:leather_helmet 1", "start road", "stage road raid");
        // The first chapter ends with a Fine blade.
        Make.set(p.body.player.getMainHandItem(), Grade.FINE);
        p.put(s.x() + 3, s.z() + 3);
        p.later(60, () -> {
            Raid.begin(p.hero);
            // Runs away, and is told what came of it.
            p.later(20, () -> p.put(s.x() + 600, s.z()));
            p.until("the raid is lost by running away", 400, () -> Raid.wave() == 0 && Raid.foremost().isEmpty() && p.body.player.getX() > s.x() + 500
                    && p.people(n -> n.role().id().equals("levy")).isEmpty() && helper.getTick() > 350, () -> { }, () -> {
                        helper.assertTrue(p.at("road") == 4, "a lost raid ends the story");
                        p.put(s.x() + 3, s.z() + 3);
                        p.later(60, () -> hold(helper, p, 2));
                    });
        });
    }

    private void hold(GameTestHelper helper, Player p, int more) {
        p.body.player.setHealth(p.body.player.getMaxHealth());
        p.tonics = 0;
        Raid.begin(p.hero);
        boolean[] seen = new boolean[1];
        int[] waiting = new int[1];
        p.until("the village is held", 12000, () -> p.at("road") == 5 || p.body.player.isDeadOrDying() && Raid.wave() == 0, () -> {
            seen[0] |= !p.people(n -> n.role().id().equals("hamo")).isEmpty();
            if (helper.getTick() % 2000 == 0) {
                DynastyMod.LOG.info("Chapters: wave {} at tick {}, defender at {} with {} health and {} tonics in, against {}", Raid.wave(), helper.getTick(), p.body.player.blockPosition(),
                        p.body.player.getHealth(), p.tonics, p.people(n -> n.isEnemy(p.body.player)).stream().map(n -> n.role().id() + " at " + n.blockPosition() + " with " + n.getHealth()).toList());
            }
            // The reeve's advice: stand on the green with the others and let them come. Whoever stays away with a bow is fetched.
            boolean close = Raid.foremost().map(o -> o.distanceTo(p.body.player.position()) < 11).orElse(false);
            waiting[0] = close || Raid.foremost().isEmpty() ? 0 : waiting[0] + 1;
            if (close || waiting[0] > 400) {
                p.fight();
            } else {
                p.fall();
            }
        }, () -> {
            if (p.at("road") == 4) {
                // Beaten, and the outlaws had their way. The horn can be blown again.
                DynastyMod.LOG.info("Chapters: the raid is lost to the outlaws, {} tonics in", p.tonics);
                helper.assertTrue(more > 0, "a careful player loses the raid time after time");
                hold(helper, p, more - 1);
                return;
            }
            DynastyMod.LOG.info("Chapters: the raid cost {} tonics", p.tonics);
            helper.assertTrue(seen[0], "Red Hamo never came");
            helper.assertTrue(p.tonics <= 10, "the raid costs " + p.tonics + " tonics");
            p.body.leave();
            helper.succeed();
        });
    }

    /** The bowls stay cold while the watch stands, and only burning stones let the story go on. */
    @GameTest(maxTicks = 20000, environment = "dynasty-gametest:alone")
    public void theWatchStonesCanBeWoken(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        Player p = new Player(helper, c.level(), 17);
        p.deeds("give dynasty:mail_armour 1", "give dynasty:mail_helmet 1", "start bell", "stage bell stones");
        stone(helper, c, p, 1);
    }

    private void stone(GameTestHelper helper, Campaign c, Player p, int number) {
        BlockPos at = Grounds.stone(c, number);
        p.put(at.getX() + 30, at.getZ());
        p.until("watch-stone " + number + " stands", 300, () -> bowl(p.level, at) != null, () -> { }, () -> {
            BlockPos bowl = bowl(p.level, at);
            touch(p, bowl);
            helper.assertTrue(p.hero.saga().quests().entries().get("bell").progress(number - 1) == 0, "the bowl burns before its watch has fallen");
            p.put(at.getX() + 8, at.getZ());
            p.until("watch " + number + " has risen", 100, () -> !p.people(n -> n.role().weapon().type() != WeaponClass.UNARMED && n.isEnemy(p.body.player)).isEmpty(), () -> { }, () ->
                    p.until("watch-stone " + number + " burns", 6000, () -> p.at("bell") == 7 || p.hero.saga().quests().entries().get("bell").progress(number - 1) == 1, () -> {
                        if (p.people(n -> n.isEnemy(p.body.player)).isEmpty()) {
                            touch(p, bowl);
                        } else {
                            p.fight();
                        }
                    }, () -> {
                        DynastyMod.LOG.info("Chapters: {} tonics after watch-stone {}", p.tonics, number);
                        if (number < 3) {
                            stone(helper, c, p, number + 1);
                            return;
                        }
                        helper.assertTrue(p.at("bell") == 7, "the vault may not be opened with all stones burning");
                        p.body.leave();
                        helper.succeed();
                    }));
        });
    }

    private static BlockPos bowl(ServerLevel level, BlockPos at) {
        BlockPos g = Footing.ground(level, at.getX(), at.getZ());
        return BlockPos.betweenClosedStream(g.offset(0, -3, 0), g.offset(0, 3, 0)).filter(q -> level.getBlockState(q).is(DynastyBlocks.LEY_SCONCE)).map(BlockPos::immutable).findFirst().orElse(null);
    }

    private static void touch(Player p, BlockPos bowl) {
        p.put(bowl.getX() + 2, bowl.getZ());
        p.body.player.gameMode.useItemOn(p.body.player, p.level, p.body.player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(bowl), Direction.EAST, bowl, false));
    }
}
