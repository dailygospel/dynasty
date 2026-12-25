package dev.dynasty.mod.war;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.battle.Motion;
import dev.dynasty.combat.battle.Order;
import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Repertoire;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Lets the battle move somebody: where the feet go, where the eyes look, and around whatever stands in the way. */
final class BattleGoal extends Goal {
    private static final float TURN = 24;
    /** In the middle of a cut nobody turns fast, so that stepping aside works. */
    private static final float CUTTING_TURN = 4;
    /** Ways around something, in the order in which they are tried. */
    private static final double[] AROUND = {35, 65, 95, 130};
    /** Blocks between somebody and what they are steered around. */
    private static final double AHEAD = 0.95;
    /** Blocks one looks for a path at once. */
    private static final double STAGE = 18;
    /** Whoever is so near to an enemy fights, and looks for no path. */
    private static final double FACE_TO_FACE = 3.5;
    /** On a path a horse goes at a trot at most, and turns so many degrees a tick. */
    private static final double TROT = 0.24;
    private static final float REIN = 14;
    /** Blocks per tick at which somebody climbs. */
    private static final double CLAMBER = 0.3;

    private final HumanoidNpc self;
    private final Service service;
    /** On which side they went around the last obstacle, and for how many ticks they stay with it. */
    private int way = 1;
    private int keep;
    private final Detour detour = new Detour();
    /** Whether they are on a ladder. */
    private boolean hangs;
    /** What they can throw; null for nearly everybody. */
    private final Repertoire magic;
    private boolean clear;

    BattleGoal(HumanoidNpc self, Service service) {
        this.self = self;
        this.service = service;
        this.magic = Repertoire.of(self);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        return true;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        self.getNavigation().stop();
    }

    @Override
    public void tick() {
        Soldier s = service.soldier();
        if (!s.up() || self.isDeadOrDying()) {
            self.feet(0, 0, 0);
            return;
        }
        if (self.getVehicle() instanceof Warhorse horse) {
            // It has run since the battle last looked, and perhaps into somebody.
            s.ride(horse.gait(), horse.getYRot());
        }
        Motion m = service.battle().field().direct(s);
        double[] held = s.hoist();
        if (held != null) {
            hang(s, m, held);
            return;
        }
        if (hangs) {
            hangs = false;
            self.setNoGravity(false);
            self.pose("", Rest.STAND);
        }
        boolean fights = s.foe() != null && s.steady();
        if (self.isAggressive() != fights) {
            self.setAggressive(fights);
        }
        if (magic != null && conjure(s)) {
            stay();
            return;
        }
        Fighter f = s.fighter();
        if (f.act() != Act.STAGGER && f.act() != Act.REEL) {
            float limit = f.isCutting() ? CUTTING_TURN : TURN;
            float yaw = HumanoidNpc.turn(self.getYRot(), (float) m.yaw(), limit);
            self.setYRot(yaw);
            self.setYHeadRot(yaw);
            self.setXRot(HumanoidNpc.turn(self.getXRot(), (float) m.pitch(), limit));
        }
        double v = Math.hypot(m.x(), m.z());
        boolean placed = s.foe() == null && !s.broken() && s.group() != null && s.group().order() == Order.HOLD;
        Mob body = self.getVehicle() instanceof Warhorse horse ? horse : self;
        // A horse that runs into something loses its speed, and still means to go on.
        detour.watch(body, body != self && body.horizontalCollision && v > 0.004 ? Math.max(v, 0.12) : v);
        if (placed && detour.makesDo(body, s.group().placeX(s), s.group().placeZ(s))) {
            stay();
            return;
        }
        if (detour.isDue()) {
            findWay(s, m, body);
        }
        Vec3 next = s.foe() != null && s.steady() && Math.hypot(s.foe().x() - s.x(), s.foe().z() - s.z()) < FACE_TO_FACE ? null : detour.next(body);
        if (self.getVehicle() instanceof Warhorse horse) {
            ride(horse, m, v, next);
        } else {
            walk(m, v, next);
        }
    }

    /** Mages stay where they are and throw what they know at whoever comes; only at arm's length do they fight like others. */
    private boolean conjure(Soldier s) {
        LivingEntity foe = s.foe() == null || !s.steady() || s.group() != null && !s.group().fire() ? null : service.battle().body(s.foe());
        if (foe == null) {
            return magic.isShaping();
        }
        double dx = foe.getX() - self.getX();
        double dz = foe.getZ() - self.getZ();
        double d = Math.hypot(dx, dz);
        if ((self.tickCount + self.getId()) % 5 == 0) {
            clear = d < Repertoire.FAR && self.hasLineOfSight(foe);
        }
        magic.tick(d, clear);
        if (!magic.isShaping() && (d < Repertoire.NEAR || d > Repertoire.STAND || !clear)) {
            return false;
        }
        float yaw = HumanoidNpc.turn(self.getYRot(), (float) Math.toDegrees(Math.atan2(-dx, dz)), TURN);
        self.setYRot(yaw);
        self.setYHeadRot(yaw);
        self.setXRot(HumanoidNpc.turn(self.getXRot(), (float) -Math.toDegrees(Math.atan2(foe.getEyeY() - 0.5 - self.getEyeY(), d)), TURN));
        return true;
    }

    /** A ladder holds them, and takes them where it goes. */
    private void hang(Soldier s, Motion m, double[] at) {
        if (!hangs) {
            hangs = true;
            self.setNoGravity(true);
            self.pose("climb", Rest.STAND);
        }
        self.setYRot((float) m.yaw());
        self.setYHeadRot((float) m.yaw());
        self.yBodyRot = (float) m.yaw();
        self.feet(0, 0, 0);
        self.setDeltaMovement(Vec3.ZERO);
        self.resetFallDistance();
        self.setPos(at[0], at[1], at[2]);
        if (!s.climbs()) {
            hangs = false;
            self.setNoGravity(false);
            self.pose("", Rest.STAND);
        }
    }

    /** Somebody does not get on: looks for a path to where they want to go, or a good part of it. */
    private void findWay(Soldier s, Motion m, Mob body) {
        boolean placed = s.foe() == null && !s.broken() && s.group() != null && s.group().order() != Order.CHARGE && s.group().order() != Order.RETREAT;
        double dx = placed ? s.group().placeX(s) - body.getX() : s.foe() != null && !s.broken() ? s.foe().x() - body.getX() : m.x() * 1000;
        double dz = placed ? s.group().placeZ(s) - body.getZ() : s.foe() != null && !s.broken() ? s.foe().z() - body.getZ() : m.z() * 1000;
        double d = Math.hypot(dx, dz);
        double stage = detour.isLong() ? 2 * STAGE : STAGE;
        double k = d > stage ? stage / d : 1;
        double a = Math.toRadians(detour.aside());
        int x = Mth.floor(body.getX() + (dx * Math.cos(a) - dz * Math.sin(a)) * k);
        int z = Mth.floor(body.getZ() + (dz * Math.cos(a) + dx * Math.sin(a)) * k);
        // Nobody finds a path in the middle of a leap.
        if ((body.onGround() || body.isInWater()) && service.battle().mayLook()) {
            detour.look(body, new BlockPos(x, service.battle().ground().near(x, z, body.getY()), z));
        }
    }

    private void stay() {
        if (self.getVehicle() instanceof Warhorse horse) {
            horse.drive(horse.getYRot(), 0);
        } else {
            self.yBodyRot = self.getYRot();
            self.feet(0, 0, 0);
        }
    }

    /** Opens the door somebody is about to walk through. */
    private void open(Vec3 next) {
        for (BlockPos p : List.of(BlockPos.containing(next), self.blockPosition())) {
            BlockState state = self.level().getBlockState(p);
            if (state.getBlock() instanceof DoorBlock door && DoorBlock.isWoodenDoor(state) && !door.isOpen(state)) {
                door.setOpen(self, self.level(), state, p, true);
            }
        }
    }

    private void ride(Warhorse horse, Motion m, double v, Vec3 next) {
        double heading = m.heading();
        double half = horse.getBbWidth() * 0.45;
        if (next != null) {
            float to = (float) Math.toDegrees(Math.atan2(horse.getX() - next.x, next.z - horse.getZ()));
            double off = Math.abs(Mth.wrapDegrees(to - horse.getYRot()));
            horse.drive(HumanoidNpc.turn(horse.getYRot(), to, REIN), off > 60 ? 0.02 : off > 25 ? TROT / 2 : TROT);
            return;
        }
        if (detour.isDesperate() && horse.horizontalCollision) {
            service.battle().ground().breakThrough(horse);
            if (climbable(-Math.sin(Math.toRadians(heading)), Math.cos(Math.toRadians(heading)), horse.getY())) {
                horse.clamber();
            }
            horse.drive(heading, Math.max(v, 0.1));
            return;
        }
        double a = Math.toRadians(heading);
        if (v > 0.03 && !free(-Math.sin(a), Math.cos(a), horse.gait() > 0.2 ? 3.2 : 1.6, half)) {
            detour.meets();
            // A horse sees a tree coming and swings around it, whatever its rider had in mind.
            steering:
            for (double turn : AROUND) {
                for (int side = way; Math.abs(side) == 1; side = side == way ? -way : 0) {
                    double b = Math.toRadians(heading + turn * side);
                    if (free(-Math.sin(b), Math.cos(b), 2.4, half)) {
                        way = side;
                        heading = horse.getYRot() + Math.clamp(Mth.wrapDegrees((float) (heading + turn * way) - horse.getYRot()), -9, 9);
                        v = Math.min(v, 0.3);
                        break steering;
                    }
                }
            }
        }
        horse.drive(heading, v);
    }

    private void walk(Motion m, double v, Vec3 next) {
        self.yBodyRot = self.getYRot();
        if (v < 1e-4) {
            self.feet(0, 0, 0);
            return;
        }
        double x = m.x() / v;
        double z = m.z() / v;
        double half = self.getBbWidth() * 0.45;
        if (keep > 0) {
            keep--;
        }
        if (next != null) {
            open(next);
            double d = Math.max(0.01, Math.hypot(next.x - self.getX(), next.z - self.getZ()));
            x = (next.x - self.getX()) / d;
            z = (next.z - self.getZ()) / d;
            v = Math.max(v, 0.1);
        } else if (v > 0.03 && !free(x, z, AHEAD, half)) {
            detour.meets();
            if (keep == 0) {
                way = clearer(x, z, half);
                keep = 40;
            }
            for (double turn : AROUND) {
                double a = Math.toRadians(turn * way);
                double tx = x * Math.cos(a) - z * Math.sin(a);
                double tz = z * Math.cos(a) + x * Math.sin(a);
                if (free(tx, tz, AHEAD, half)) {
                    x = tx;
                    z = tz;
                    break;
                }
            }
        }
        double yaw = Math.toRadians(self.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        self.feet(x * fx + z * fz, x * fz - z * fx, v);
        if (self.isInWater() || self.horizontalCollision && self.onGround() && v > 0.05 && !detour.isDue() && Combat.of(self).fighter().act() == Act.READY) {
            self.getJumpControl().jump();
        }
        if (self.horizontalCollision && detour.isDesperate()) {
            service.battle().ground().breakThrough(self);
        }
        if (self.horizontalCollision && (self.isInWater() || detour.isDesperate()) && climbable(x, z, self.getY())) {
            // Out of the river, or up a bank, with hands and feet.
            Vec3 now = self.getDeltaMovement();
            self.setDeltaMovement(now.x, Math.max(now.y, CLAMBER), now.z);
        }
    }

    /** The side on which an obstacle ends sooner. */
    private int clearer(double x, double z, double half) {
        for (double turn : AROUND) {
            double a = Math.toRadians(turn);
            boolean one = free(x * Math.cos(a) - z * Math.sin(a), z * Math.cos(a) + x * Math.sin(a), AHEAD, half);
            boolean two = free(x * Math.cos(a) + z * Math.sin(a), z * Math.cos(a) - x * Math.sin(a), AHEAD, half);
            if (one != two) {
                return one ? 1 : -1;
            }
        }
        return way;
    }

    private boolean climbable(double x, double z, double y) {
        return service.battle().ground().climbable(self.getX() + x, y, self.getZ() + z);
    }

    private boolean free(double x, double z, double far, double half) {
        return service.battle().ground().free(self.getX(), self.getVehicle() instanceof Warhorse h ? h.getY() : self.getY(), self.getZ(), x, z, far, half);
    }
}
