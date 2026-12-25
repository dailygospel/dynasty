package dev.dynasty.mod.gametest;

import dev.dynasty.combat.mounted.Gallop;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Retinue.Comrade;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.work.Contract;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * Leads a companion and somebody under escort about, on foot and on horseback, and watches every single tick of how they
 * come along: nobody may jump from one place to another, stop and start, or run in circles.
 */
public final class FollowGameTests {
    private static final int SIGHT = 8;
    /** Ticks in which everybody appears, and gets into the saddle if there is one. */
    private static final int GATHER = 60;
    /** Blocks per tick no legs can make, nor those of a horse. */
    private static final double JUMP = 1.2;

    /** What somebody's way looked like. */
    private static final class Trace {
        Vec3 at;
        Vec3 step = Vec3.ZERO;
        int ticks;
        int jumps;
        /** Ticks in which they all but stood while their leader went on and they were behind, and in which they turned on the spot. */
        int halts;
        int swerves;
        double farthest;
        double apart;
    }

    /** A leader on a course of straight lines, seen from where they start: x, z, blocks per tick. */
    private static final class Walk {
        final GameTestHelper helper;
        final ServerLevel level = CampaignManager.campaign().level();
        final Swordsman body;
        final Hero hero;
        final double[][] course;
        final Vec3 start;
        final Map<HumanoidNpc, Trace> traces = new HashMap<>();
        Warhorse horse;
        int clock;
        int leg;
        double speed;
        int waited;
        int resting;
        int expected = 2;
        /** Share of the time somebody may stand and wait although their leader goes on. */
        double patience = 0.04;
        /** Runs every tick once the leader is on their way. */
        Runnable each = () -> { };

        Walk(GameTestHelper helper, int place, String mount, double[]... course) {
            this.helper = helper;
            this.course = course;
            body = new Swordsman(level, new Vec3(0, 0, 0), null, null, place);
            level.getServer().getPlayerList().setViewDistance(SIGHT);
            level.getServer().getPlayerList().setSimulationDistance(SIGHT);
            hero = Heroes.of(body.player);
            hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
            BlockPos p = Footing.ground(level, 24000 + place * 600, 24000);
            start = Vec3.atBottomCenterOf(p);
            body.player.teleportTo(start.x, start.y, start.z);
            if (mount != null) {
                horse = Horses.create(level, mount);
                horse.setOwner(body.player);
                horse.snapTo(start.x, start.y, start.z, 0, 0);
            }
            hero.perform(Deed.parse("join brannoc"));
            hero.saga().accept(new Contract("test-escort-" + place, Contract.Kind.ESCORT, 0, 1, "", 0, "Wilmot", 10, 1, 9999));
        }

        /** Hires soldiers as well. */
        Walk with(int soldiers) {
            Troop t = Campaign.rules().troops().values().stream().filter(k -> k.tier() == 2).findFirst().orElseThrow();
            for (int i = 0; i < soldiers; i++) {
                hero.saga().company().hire(t, t.title(), i, 0, hero.sheet(), 12);
            }
            expected = (int) hero.saga().company().people().size() + 1;
            return this;
        }

        Entity mover() {
            return horse == null ? body.player : horse;
        }

        List<HumanoidNpc> people() {
            return level.getEntitiesOfClass(HumanoidNpc.class, body.player.getBoundingBox().inflate(120), n -> n.isAlive() && n.purpose() instanceof Comrade c && c.leader() == body.player);
        }

        /** Whether everybody is there and can move. */
        private boolean isGathered() {
            List<HumanoidNpc> all = people();
            return all.size() == expected && all.stream().allMatch(n -> level.isPositionEntityTicking(n.blockPosition()));
        }

        /** @return whether the whole course is done, and everybody has had time to arrive */
        boolean tick() {
            level.getChunkSource().move(body.player);
            if (!level.isPositionEntityTicking(body.player.blockPosition())) {
                LockSupport.parkNanos(2_000_000);
                helper.assertTrue(waited++ < 20000, "the land does not load");
                return false;
            }
            if (clock == 0 && horse != null) {
                level.addFreshEntity(horse);
                body.player.startRiding(horse, true, false);
            }
            if (++clock < GATHER) {
                go(0, 0);
                if (!isGathered()) {
                    // On a busy machine the land behind the leader wakes up later than the land under them.
                    clock = 1;
                    helper.assertTrue(waited++ < 20000, people().size() + " came along instead of " + expected + ", or the land under them does not load");
                }
                return false;
            }
            if (clock == GATHER) {
                waited = 0;
                helper.assertTrue(people().size() == expected, people().size() + " came along instead of " + expected);
            }
            // Slimes like flat land, and would be a reason to stay behind.
            level.getEntitiesOfClass(Mob.class, body.player.getBoundingBox().inflate(48), m -> m instanceof Enemy).forEach(Entity::discard);
            each.run();
            boolean moves = leg < course.length;
            if (moves) {
                double[] to = course[leg];
                double dx = start.x + to[0] - mover().getX();
                double dz = start.z + to[1] - mover().getZ();
                double d = Math.hypot(dx, dz);
                speed += Math.clamp(to[2] - speed, -0.03, horse == null ? 0.05 : 0.0105);
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float next = horse == null ? HumanoidNpc.turn(mover().getYRot(), yaw, 25) : (float) Gallop.turn(mover().getYRot(), yaw, speed);
                mover().setYRot(next);
                body.player.setYRot(next);
                body.player.setYHeadRot(next);
                body.player.yBodyRot = next;
                go(speed, next);
                if (d < (horse == null ? 0.25 : 4)) {
                    leg++;
                }
                helper.assertTrue(waited++ < 6000, "the leader cannot get past leg " + leg + " at " + mover().position().subtract(start));
            } else {
                speed = 0;
                go(0, 0);
                resting++;
            }
            for (HumanoidNpc n : people()) {
                watch(n, traces.computeIfAbsent(n, k -> new Trace()), moves);
            }
            return resting > 100;
        }

        private void go(double v, float yaw) {
            double a = Math.toRadians(yaw);
            Entity e = mover();
            Vec3 step = new Vec3(-Math.sin(a) * v, 0, Math.cos(a) * v);
            if (horse == null && e.horizontalCollision && e.onGround()) {
                // A player jumps.
                e.move(MoverType.SELF, new Vec3(0, 1.1, 0));
                e.move(MoverType.SELF, step);
            } else {
                e.move(MoverType.SELF, step.add(0, e.onGround() ? -0.08 : -0.4, 0));
            }
            e.setDeltaMovement(Vec3.ZERO);
        }

        private void watch(HumanoidNpc n, Trace t, boolean moves) {
            Vec3 now = n.position();
            double d = Math.hypot(now.x - body.player.getX(), now.z - body.player.getZ());
            if (t.at != null) {
                Vec3 step = now.subtract(t.at).multiply(1, 0, 1);
                double v = step.length();
                if (v > JUMP) {
                    t.jumps++;
                } else if (moves && clock > GATHER + 60) {
                    if (d > 5 && v < speed * 0.3) {
                        t.halts++;
                    }
                    if (v > 0.04 && t.step.length() > 0.04 && step.normalize().dot(t.step.normalize()) < 0.7) {
                        t.swerves++;
                    }
                }
                t.step = step;
                t.ticks++;
            }
            t.at = now;
            t.farthest = Math.max(t.farthest, d);
            t.apart = d;
            if (Boolean.getBoolean("dynasty.follow.trace") && clock % 5 == 0) {
                DynastyMod.LOG.info("follow {} {} leader {} v {} | {} at {} step {} d {}", body.player.getId(), clock, brief(mover().position().subtract(start)), "%.2f".formatted(speed),
                        n.role().id(), brief(now.subtract(start)), "%.2f".formatted(t.step.length()), "%.1f".formatted(d));
            }
        }

        private static String brief(Vec3 v) {
            return "(%.1f %.1f %.1f)".formatted(v.x, v.y, v.z);
        }
    }

    private static void lead(GameTestHelper helper, String what, Walk w, double farthest) {
        List<String> wrong = new ArrayList<>();
        helper.onEachTick(() -> {
            if (!w.body.player.isRemoved() && w.tick()) {
                w.traces.forEach((n, t) -> {
                    String s = "%s, %s: %d ticks, %d jumps, %d halts, %d swerves, %.1f blocks behind at most, %.1f in the end%s".formatted(what, n.role().id(), t.ticks, t.jumps,
                            t.halts, t.swerves, t.farthest, t.apart, (n.getVehicle() instanceof Warhorse ? ", mounted" : "") + (n.getTarget() == null ? "" : ", fights " + n.getTarget()));
                    DynastyMod.LOG.info("Follow: {}", s);
                    if (t.jumps > 0 || t.halts > t.ticks * w.patience || t.swerves > t.ticks / 40 || t.farthest > farthest || t.apart > 9 || (w.horse != null) != n.isPassenger()) {
                        wrong.add(s);
                    }
                });
                w.body.leave();
                helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
                helper.succeed();
            }
        });
    }

    private static final double[][] SQUARE = {{0, 40, 0.2}, {40, 40, 0.2}, {40, 0, 0.28}, {0, 0, 0.28}, {20, 30, 0.2}};
    private static final double[][] RIDE = {{0, 70, 0.5}, {70, 70, 0.5}, {70, 0, 0.5}, {0, 0, 0.25}, {0, 60, 0.5}};

    /** On open ground, walking and running. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyWalkAlong(GameTestHelper helper) {
        lead(helper, "on foot", new Walk(helper, 0, null, SQUARE), 10);
    }

    /** On open ground, on horseback: at a gallop, around corners and at a trot. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyRideAlong(GameTestHelper helper) {
        lead(helper, "on horseback", new Walk(helper, 1, "rouncey", RIDE), 20);
    }

    private static Walk obstructed(GameTestHelper helper, int place, String mount, double pace) {
        Walk w = new Walk(helper, place, mount, new double[][] {{0, 40, pace}, {12, 46, pace}, {12, 80, pace}, {-14, 80, pace}, {-14, 20, pace}});
        BlockPos s = BlockPos.containing(w.start);
        // Trees everywhere but on the leader's own way, a wall with a gap in it, and steps up to a bank and down again.
        for (int x = -24; x <= 24; x += 4) {
            for (int z = 8; z <= 36; z += 4) {
                int off = Math.floorMod(z / 4, 2) * 2;
                if (Math.abs(x + off) > 2 && Math.abs(x + off + 14) > 2) {
                    for (int y = 0; y < 5; y++) {
                        w.level.setBlockAndUpdate(s.offset(x + off, y, z), Blocks.OAK_LOG.defaultBlockState());
                    }
                }
            }
        }
        for (int x = -10; x <= 30; x++) {
            for (int y = 0; y < 4; y++) {
                if (Math.abs(x - 12) > 2) {
                    w.level.setBlockAndUpdate(s.offset(x, y, 58), Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
        }
        for (int x = 4; x <= 20; x++) {
            for (int z = 66; z <= 72; z++) {
                w.level.setBlockAndUpdate(s.offset(x, 0, z), Blocks.DIRT.defaultBlockState());
            }
        }
        return w;
    }

    /** Between trees, through a gap in a wall and over a bank. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyFindTheirWayOnFoot(GameTestHelper helper) {
        lead(helper, "on foot between trees", obstructed(helper, 2, null, 0.2), 10);
    }

    /** The same on horseback. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyFindTheirWayOnHorseback(GameTestHelper helper) {
        lead(helper, "on horseback between trees", obstructed(helper, 3, "rouncey", 0.3), 18);
    }

    /** Eight of them in one party, around the same corners. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void aCompanyRidesAlong(GameTestHelper helper) {
        lead(helper, "a company on horseback", new Walk(helper, 4, "rouncey", RIDE).with(6), 20);
    }

    private static Walk river(GameTestHelper helper, int place, String mount) {
        Walk w = new Walk(helper, place, mount, new double[][] {{0, 18, 0.2}, {0, 30, 0.1}, {0, 60, 0.2}});
        BlockPos s = BlockPos.containing(w.start);
        int[] depth = {1, 2, 2, 2, 2, 1};
        for (int x = -40; x <= 40; x++) {
            for (int i = 0; i < depth.length; i++) {
                for (int y = 1; y <= depth[i]; y++) {
                    w.level.setBlockAndUpdate(s.offset(x, -y, 20 + i), Blocks.WATER.defaultBlockState());
                }
            }
        }
        return w;
    }

    /** Through a river that has to be swum. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyCrossARiver(GameTestHelper helper) {
        lead(helper, "on foot through a river", river(helper, 5, null), 10);
    }

    /** The same on horseback. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyRideThroughARiver(GameTestHelper helper) {
        lead(helper, "on horseback through a river", river(helper, 6, "rouncey"), 20);
    }

    /** Into a house whose door falls shut behind the leader, up the stairs, and down and out again. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyFollowThroughDoorsAndUpStairs(GameTestHelper helper) {
        house(helper, 7);
    }

    /** Once more: who comes to the door first is a matter of chance. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyFollowThroughDoorsAgain(GameTestHelper helper) {
        house(helper, 9);
    }

    private static void house(GameTestHelper helper, int place) {
        Walk w = new Walk(helper, place, null, new double[][] {{0, 13, 0.2}, {0, 26, 0.2}, {8, 26, 0.2}, {8, 24, 0.2}, {8, 26, 0.2}, {0, 26, 0.2}, {0, 18, 0.2}, {0, 0, 0.2}});
        BlockPos s = BlockPos.containing(w.start);
        for (int x = -3; x <= 11; x++) {
            for (int z = 12; z <= 30; z++) {
                for (int y = 0; y < 9; y++) {
                    if ((x == -3 || x == 11 || z == 12 || z == 30) && !(x == 0 && z == 12 && y < 2)) {
                        w.level.setBlockAndUpdate(s.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
                    }
                }
            }
        }
        // Four steps up along the back wall, and a gallery at their head.
        for (int x = 2; x <= 10; x++) {
            for (int z = x < 6 ? 25 : 22; z <= (x < 6 ? 27 : 29); z++) {
                w.level.setBlockAndUpdate(s.offset(x, Math.min(3, x - 2), z), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, net.minecraft.core.Direction.SOUTH);
        BlockPos sill = s.offset(0, 0, 12);
        w.level.setBlock(sill, door, 2);
        w.level.setBlock(sill.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
        boolean[] near = {false};
        w.each = () -> {
            boolean now = w.body.player.distanceToSqr(Vec3.atBottomCenterOf(sill)) < 4;
            if (now || near[0]) {
                near[0] = now;
                ((DoorBlock) Blocks.OAK_DOOR).setOpen(null, w.level, w.level.getBlockState(sill), sill, now);
            }
        };
        // Somebody has to open the door again, and there is room for one at a time.
        w.patience = 0.1;
        lead(helper, "through a door and up the stairs", w, 18);
    }

    /** Somebody walled in cannot follow. They turn up again, and it is the only time that anybody does. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void whoeverIsLostTurnsUpAgain(GameTestHelper helper) {
        Walk w = new Walk(helper, 8, null, new double[][] {{0, 60, 0.2}, {60, 60, 0.2}});
        boolean[] shut = {false};
        w.each = () -> {
            if (!shut[0]) {
                shut[0] = true;
                // One room for all: a wall between them would go up inside whoever stands there.
                BlockPos low = w.people().stream().map(HumanoidNpc::blockPosition).reduce(BlockPos::min).orElseThrow().offset(-2, 0, -2);
                BlockPos high = w.people().stream().map(HumanoidNpc::blockPosition).reduce(BlockPos::max).orElseThrow().offset(2, 3, 2);
                for (BlockPos p : BlockPos.betweenClosed(low, high)) {
                    if (p.getX() == low.getX() || p.getX() == high.getX() || p.getZ() == low.getZ() || p.getZ() == high.getZ() || p.getY() == high.getY()) {
                        w.level.setBlockAndUpdate(p, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
        };
        helper.onEachTick(() -> {
            if (!w.body.player.isRemoved() && w.tick()) {
                w.body.leave();
                w.traces.forEach((n, t) -> {
                    DynastyMod.LOG.info("Follow: walled in, {}: {} jumps, {} blocks away in the end", n.role().id(), t.jumps, (int) t.apart);
                    helper.assertTrue(t.jumps == 1 && t.apart < 9, n.role().id() + " jumped " + t.jumps + " times and is " + t.apart + " blocks away");
                });
                helper.succeed();
            }
        });
    }

    /** A companion takes on an outlaw near their leader and beats them. */
    @GameTest(maxTicks = 40000, environment = "dynasty-gametest:followers")
    public void theyFightForTheirLeader(GameTestHelper helper) {
        Walk w = new Walk(helper, 10, null, new double[][] {{0, 1, 0.2}});
        HumanoidNpc[] outlaw = {null};
        int[] left = {1200};
        helper.onEachTick(() -> {
            if (w.body.player.isRemoved()) {
                return;
            }
            if (outlaw[0] == null) {
                if (w.tick()) {
                    outlaw[0] = CombatGameTests.person(w.level, "cutthroat", w.body.player.position().add(0, 0, 6));
                }
                return;
            }
            w.level.getChunkSource().move(w.body.player);
            w.body.player.setHealth(w.body.player.getMaxHealth());
            if (!outlaw[0].isAlive()) {
                w.body.leave();
                helper.succeed();
                return;
            }
            helper.assertTrue(left[0]-- > 0, "nobody helps");
        });
    }
}
