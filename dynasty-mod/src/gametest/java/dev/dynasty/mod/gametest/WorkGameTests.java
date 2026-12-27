package dev.dynasty.mod.gametest;

import dev.dynasty.combat.Role;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.saga.Answers;
import dev.dynasty.mod.saga.Talks;
import dev.dynasty.mod.work.Hired;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.SitePlan;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.phys.AABB;

/** Does every kind of work from a notice board that takes place in the world, from the notice to the pay. */
public final class WorkGameTests {
    private static final int DAY = 24000;

    /** Somebody at work. */
    private static final class Job {
        final GameTestHelper helper;
        final Campaign c = CampaignManager.campaign();
        final ChapterGameTests.Player p;
        final Contract w;

        Job(GameTestHelper helper, long seed, Predicate<Contract> which) {
            this.helper = helper;
            p = new ChapterGameTests.Player(helper, c.level(), seed);
            w = c.sim().map().sites().stream().map(SettlementSite::id).filter(id -> !c.sim().state().settlements().get(id).ruined())
                    .flatMap(id -> Answers.board(p.hero, id).stream()).filter(which).findFirst().orElseThrow(() -> new AssertionError("no board has such work"));
            p.hero.saga().accept(w);
        }

        Job(GameTestHelper helper, long seed, Contract.Kind kind) {
            this(helper, seed, w -> w.kind() == kind);
        }

        void step(String key) {
            helper.assertTrue(Answers.step(p.hero, w).equals("dynasty.work.step." + key), "the journal says " + Answers.step(p.hero, w) + " instead of " + key);
        }

        /** Goes to where the work is. */
        BlockPos go() {
            BlockPos at = Worksites.place(c, w);
            p.put(at.getX() + 26, at.getZ());
            return at;
        }

        /** Waits for the scene. Tests run much faster than the land around it loads. */
        void arrive(String what, BooleanSupplier done, Runnable then) {
            BlockPos at = Worksites.place(c, w);
            p.until(what, 3000, done, () -> {
                healthy();
                if (!p.level.isPositionEntityTicking(at)) {
                    LockSupport.parkNanos(2_000_000);
                }
            }, then);
        }

        List<HumanoidNpc> outlaws() {
            return p.people(n -> n.purpose() instanceof Hired h && h.work() == w && !n.isOpen());
        }

        void strike(LivingEntity e) {
            e.hurtServer(p.level, p.body.player.damageSources().playerAttack(p.body.player), 400);
        }

        void healthy() {
            p.body.player.setHealth(p.body.player.getMaxHealth());
            p.fall();
        }

        void clear() {
            healthy();
            outlaws().forEach(this::strike);
        }

        void night() {
            var clock = p.level.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD);
            long now = p.level.getOverworldClockTime();
            p.level.getServer().clockManager().setTotalTicks(clock, now + Math.floorMod(15000 - now, (long) DAY));
        }

        void end() {
            Answers.hush(p.hero);
            p.body.leave();
            helper.succeed();
        }
    }

    /** An outlaw who is beaten kneels, and is taken along. */
    @GameTest(maxTicks = 6000, environment = "dynasty-gametest:work")
    public void workBounty(GameTestHelper helper) {
        Job j = new Job(helper, 1, Contract.Kind.BOUNTY);
        j.step("bounty");
        j.go();
        j.arrive("the outlaw is there", () -> Worksites.person(j.p.hero, j.w) != null, () -> {
            helper.assertTrue(j.outlaws().size() == 1 + j.w.band(), "there are " + j.outlaws().size() + " outlaws");
            j.p.until("the outlaw kneels", 200, () -> Worksites.person(j.p.hero, j.w).isOpen() && j.outlaws().isEmpty(), j::clear, () -> {
                Talks.begin(j.p.body.player, Worksites.person(j.p.hero, j.w));
                helper.assertTrue(Answers.asked(j.p.hero), "the outlaw has nothing to say");
                Answers.give(j.p.hero, 0);
                helper.assertTrue(j.w.isReady(), "bringing in the outlaw does not finish the work");
                j.end();
            });
        });
    }

    /** Whoever sees less far than the scene is awake has the land under it put away. The outlaw is there again when they come back. */
    @GameTest(maxTicks = 7000, environment = "dynasty-gametest:work")
    public void workOutlastsTheLandBeingPutAway(GameTestHelper helper) {
        Job j = new Job(helper, 11, Contract.Kind.BOUNTY);
        BlockPos at = j.go();
        j.arrive("the outlaw is there", () -> Worksites.person(j.p.hero, j.w) != null, () -> {
            HumanoidNpc first = Worksites.person(j.p.hero, j.w);
            List<HumanoidNpc> all = j.p.people(n -> n.purpose() instanceof Hired h && h.work() == j.w);
            j.p.put(at.getX() + 110, at.getZ());
            all.forEach(n -> n.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK));
            j.p.later(30, () -> {
                helper.assertTrue(!j.w.isReady() && Worksites.person(j.p.hero, j.w) == null, "somebody who was put away still counts as there, or as beaten");
                j.go();
                j.arrive("the outlaw is there again", () -> Worksites.person(j.p.hero, j.w) != null, () -> {
                    helper.assertTrue(Worksites.person(j.p.hero, j.w) != first, "the outlaw of before is still the one");
                    helper.assertTrue(j.outlaws().size() == 1 + j.w.band(), "there are " + j.outlaws().size() + " outlaws");
                    j.end();
                });
            });
        });
    }

    /** The same with a camp that is to be cleared: nobody is paid for having walked away from it. */
    @GameTest(maxTicks = 7000, environment = "dynasty-gametest:work")
    public void workIsNotDoneByWalkingAwayFromACamp(GameTestHelper helper) {
        Job j = new Job(helper, 12, w -> w.kind() == Contract.Kind.CLEAR);
        var camp = j.c.sim().map().pointsOfInterest().get(j.w.to());
        int left = j.w.left();
        j.p.put(camp.x() + 40, camp.z());
        Supplier<List<HumanoidNpc>> band = () -> j.p.level.getEntitiesOfClass(HumanoidNpc.class, new AABB(camp.x() - 30, -64, camp.z() - 30, camp.x() + 30, 320, camp.z() + 30),
                n -> n.isAlive() && n.role().side() == Role.Side.OUTLAW && n.purpose() != Purpose.NONE);
        BooleanSupplier there = () -> {
            if (band.get().isEmpty()) {
                LockSupport.parkNanos(2_000_000);
            }
            return !band.get().isEmpty();
        };
        j.p.until("the camp is awake", 3000, there, j::healthy, () -> {
            List<HumanoidNpc> all = band.get();
            j.p.put(camp.x() + 120, camp.z());
            all.forEach(n -> n.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK));
            j.p.later(60, () -> {
                j.p.put(camp.x() + 40, camp.z());
                j.p.until("the camp is awake again", 3000, there, j::healthy, () -> j.p.later(90, () -> {
                    helper.assertTrue(!j.w.isReady() && j.w.left() == left, "the camp counts as cleared, with " + j.w.left() + " of " + left + " left");
                    j.end();
                }));
            });
        });
    }

    /** Every wolf counts, and the last one is the end of it. */
    @GameTest(maxTicks = 6000, environment = "dynasty-gametest:work")
    public void workHunt(GameTestHelper helper) {
        Job j = new Job(helper, 2, Contract.Kind.HUNT);
        j.step("hunt");
        j.go();
        j.arrive("the pack is there", () -> pack(j).size() == j.w.units(), () -> {
            // From as far as a bow carries: the rest have to mind that too.
            BlockPos at = Worksites.place(j.c, j.w);
            j.p.put(at.getX() + 44, at.getZ());
            // A sheep in their midst does not keep them from whoever shot one of them.
            Sheep sheep = EntityTypes.SHEEP.create(j.p.level, EntitySpawnReason.EVENT);
            sheep.snapTo(at.getX() + 0.5, pack(j).getLast().getY(), at.getZ() + 0.5);
            sheep.setNoAi(true);
            sheep.setPermanentlyInvulnerable(true);
            j.p.level.addFreshEntity(sheep);
            j.strike(pack(j).getFirst());
            j.p.until("one is counted", 100, () -> j.w.left() == j.w.units() - 1, j::healthy, () -> {
                j.p.until("the others come for revenge", 200, () -> pack(j).stream().anyMatch(w -> w.getTarget() == j.p.body.player), j::healthy, () ->
                        j.p.until("they run all the way", 600, () -> pack(j).stream().allMatch(n -> n.distanceTo(j.p.body.player) < 6), j::healthy, () ->
                        j.p.until("the pack is gone", 300, j.w::isReady, () -> {
                            j.healthy();
                            pack(j).forEach(j::strike);
                        }, () -> {
                            sheep.discard();
                            j.end();
                        })));
            });
        });
    }

    private static List<Wolf> pack(Job j) {
        return j.p.level.getEntitiesOfClass(Wolf.class, j.p.body.player.getBoundingBox().inflate(100), w -> w.isAlive() && Worksites.isBeast(w));
    }

    private static List<Keepsake> things(Job j) {
        BlockPos at = Worksites.place(j.c, j.w);
        // The test server is flat, whatever the map says.
        return j.p.level.getEntitiesOfClass(Keepsake.class, new AABB(at).inflate(60, 300, 60));
    }

    /** What was lost lies where nobody sees it from the road, can be picked up, and is then to be brought back. */
    @GameTest(maxTicks = 6000, environment = "dynasty-gametest:work")
    public void workSearch(GameTestHelper helper) {
        Job j = new Job(helper, 3, w -> w.kind() == Contract.Kind.SEARCH && w.band() == 0);
        j.step("search");
        j.go();
        j.arrive("it lies there", () -> things(j).size() == 1, () -> {
            j.p.put(things(j).getFirst().getBlockX() + 1, things(j).getFirst().getBlockZ());
            things(j).getFirst().interact(j.p.body.player, InteractionHand.MAIN_HAND, things(j).getFirst().position());
            helper.assertTrue(Answers.asked(j.p.hero), "nothing is said about what was found");
            Answers.give(j.p.hero, 0);
            helper.assertTrue(j.w.isReady(), "finding it does not finish the work");
            j.p.until("it is gone", 100, () -> things(j).isEmpty(), j::healthy, j::end);
        });
    }

    /** Every herb counts. */
    @GameTest(maxTicks = 6000, environment = "dynasty-gametest:work")
    public void workForage(GameTestHelper helper) {
        Job j = new Job(helper, 4, Contract.Kind.FORAGE);
        j.step("forage");
        j.go();
        j.arrive("it grows there", () -> things(j).size() == j.w.units(), () -> {
            List.copyOf(things(j)).forEach(k -> {
                j.p.put(k.getBlockX() + 1, k.getBlockZ());
                k.interact(j.p.body.player, InteractionHand.MAIN_HAND, k.position());
            });
            helper.assertTrue(j.w.isReady(), "still to find: " + j.w.left());
            j.end();
        });
    }

    /** A prisoner does not leave while they are guarded, then walks along, and home is where the pay is. */
    @GameTest(maxTicks = 7000, environment = "dynasty-gametest:work")
    public void workRescue(GameTestHelper helper) {
        Job j = new Job(helper, 5, Contract.Kind.RESCUE);
        j.step("rescue");
        j.go();
        j.arrive("the prisoner is there", () -> Worksites.person(j.p.hero, j.w) != null, () -> {
            helper.assertTrue(j.outlaws().size() == j.w.band(), "there are " + j.outlaws().size() + " outlaws");
            Talks.begin(j.p.body.player, Worksites.person(j.p.hero, j.w));
            Answers.give(j.p.hero, 0);
            Answers.hush(j.p.hero);
            helper.assertTrue(!j.w.hasGuest(), "the prisoner walks away under the eyes of the guards");
            j.p.until("the guards are gone", 200, () -> j.outlaws().isEmpty(), j::clear, () -> j.p.later(15, () -> {
                Talks.begin(j.p.body.player, Worksites.person(j.p.hero, j.w));
                Answers.give(j.p.hero, 0);
                Answers.hush(j.p.hero);
                helper.assertTrue(j.w.hasGuest(), "the prisoner stays");
                j.step("home");
                helper.assertTrue(j.p.people(n -> n.getName().getString().contains(j.w.who())).size() == 1, "there should be one " + j.w.who());
                SettlementSite s = j.c.sim().map().site(new SettlementId(j.w.from()));
                j.p.put(s.x() + 2, s.z() + 2);
                j.p.until("they are home", 1500, j.w::isReady, j::healthy, j::end);
            }));
        });
    }

    /** Raiders come by night to whoever waits for them; whoever leaves has to stand guard another time. */
    @GameTest(maxTicks = 8000, environment = "dynasty-gametest:work")
    public void workWatch(GameTestHelper helper) {
        Job j = new Job(helper, 6, Contract.Kind.WATCH);
        SettlementSite s = j.c.sim().map().site(new SettlementId(j.w.from()));
        j.p.put(s.x() + 2, s.z() + 2);
        j.night();
        j.step("watch.night");
        j.p.until("the raiders come", 1500, () -> j.outlaws().size() == j.w.units(), j::healthy, () -> {
            j.step("raid");
            j.p.put(s.x() + 500, s.z());
            j.p.until("they are gone with whoever ran away", 200, () -> !Worksites.isRaided(j.p.hero, j.w), j::healthy, () -> {
                helper.assertTrue(j.w.left() == j.w.units(), "running away counts as a victory");
                j.p.put(s.x() + 2, s.z() + 2);
                j.p.until("they come again", 1500, () -> Worksites.isRaided(j.p.hero, j.w), j::healthy, () ->
                        j.p.until("the village is safe", 300, j.w::isReady, j::clear, j::end));
            });
        });
    }

    /** Whoever is after a traveller strikes far from any village, and only once. */
    @GameTest(maxTicks = 7000, environment = "dynasty-gametest:work")
    public void workAmbush(GameTestHelper helper) {
        Job j = new Job(helper, 7, w -> w.kind() == Contract.Kind.ESCORT && w.band() > 0);
        j.step("escort");
        // The place where wolves would be is as lonely as any.
        SettlementSite s = j.c.sim().map().site(new SettlementId(j.w.from()));
        int[] at = {0, 0};
        for (int d = 200; d < 900 && at[0] == 0; d += 20) {
            for (int k = 0; k < 8 && at[0] == 0; k++) {
                int x = s.x() + (int) (Math.cos(k * Math.PI / 4) * d);
                int z = s.z() + (int) (Math.sin(k * Math.PI / 4) * d);
                if (j.c.planAt(new BlockPos(x, 64, z), 150) == null) {
                    at = new int[] {x, z};
                }
            }
        }
        j.p.put(at[0], at[1]);
        j.p.until("somebody blocks the road", 1200, () -> !j.outlaws().isEmpty(), j::healthy, () -> {
            helper.assertTrue(j.w.left() == 0 && j.w.hasGuest(), "it could happen again");
            j.p.until("the road is free", 300, () -> j.outlaws().isEmpty(), j::clear, () -> j.p.later(400, () -> {
                helper.assertTrue(j.outlaws().isEmpty(), "they came twice");
                j.end();
            }));
        });
    }

    /** Between neighbours the road is nowhere lonely, and those who lie in wait come all the same, before the end of it. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:work")
    public void workAmbushBetweenNeighbours(GameTestHelper helper) {
        Job j = new Job(helper, 9, w -> w.kind() == Contract.Kind.ESCORT && w.band() > 0);
        j.step("escort");
        SitePlan to = j.c.plan(new SettlementId(j.w.to()));
        SettlementSite s = to.info().site();
        int[] at = {0, 0};
        for (int k = 0; k < 32 && at[0] == 0; k++) {
            int x = s.x() + (int) (Math.cos(k * Math.PI / 16) * (to.reach() + 25));
            int z = s.z() + (int) (Math.sin(k * Math.PI / 16) * (to.reach() + 25));
            var land = LiveLand.chunk(x >> 4, z >> 4);
            if (j.c.planAt(new BlockPos(x, 64, z), 0) == null && land.water(LiveLand.column(x, z)) == LandChunk.DRY) {
                at = new int[] {x, z};
            }
        }
        j.p.put(at[0], at[1]);
        helper.assertTrue(j.c.planAt(j.p.body.player.blockPosition(), 30) == to, "that is no place near " + to.info().name());
        j.p.until("somebody blocks the last stretch", 900, () -> !j.outlaws().isEmpty(), j::healthy, () -> {
            helper.assertTrue(j.w.left() == 0 && j.w.hasGuest(), "it could happen again");
            helper.assertTrue(j.outlaws().size() >= j.w.band(), "only " + j.outlaws().size() + " of " + j.w.band() + " came");
            j.end();
        });
    }

    /** A letter is for one person, who pays on the spot, and more if it came quickly. */
    @GameTest(maxTicks = 7000, environment = "dynasty-gametest:work")
    public void workLetter(GameTestHelper helper) {
        Job j = new Job(helper, 8, Contract.Kind.LETTER);
        j.step("letter");
        SettlementId to = new SettlementId(j.w.to());
        Townsfolk.Addressee a = Townsfolk.addressee(j.c, to, j.w.id().hashCode());
        j.p.put(a.at().x() + 1, a.at().z());
        long[] purse = new long[1];
        j.p.until(a.name() + " is there", 1500, () -> Townsfolk.find(to, a.slot()) != null, j::healthy, () -> {
            HumanoidNpc who = Townsfolk.find(to, a.slot());
            // If somebody of that place has fallen in another test, it is their heir who is there.
            String name = Townsfolk.addressee(j.c, to, j.w.id().hashCode()).name();
            helper.assertTrue(who.getName().getString().contains(name), name + " is called " + who.getName().getString());
            purse[0] = j.p.hero.sheet().purse();
            Talks.begin(j.p.body.player, who);
            helper.assertTrue(Answers.asked(j.p.hero), a.name() + " has nothing to say");
            Answers.give(j.p.hero, 0);
            helper.assertTrue(!Answers.has(j.p.hero, j.w), "the letter is still in the bag");
            helper.assertTrue(j.p.hero.sheet().purse() - purse[0] == j.w.pay() * 3 / 2, "paid " + (j.p.hero.sheet().purse() - purse[0]) + " for a quick letter of " + j.w.pay());
            j.end();
        });
    }
}
