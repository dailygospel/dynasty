package dev.dynasty.mod.people;

import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Walks with a leader, each in a place of their own behind them, and catches up when left behind. */
final class FollowGoal extends Goal {
    private static final double CATCH_UP = 34;
    /** People closer together than this get in each other's way. */
    private static final double ROOM = 1.5;
    private static final int SPREAD = 50;
    private static final int CONTENT = 30;
    /** Thoughts, one every other tick, without coming any closer after which there is no way: the leader jumped off a wall, or a door fell shut. */
    private static final int LOST = 50;
    /** Thoughts on another floor than the leader after which the stairs have taken too long, however close they lead. */
    private static final int UPSTAIRS = 75;
    private static final double FLOOR = 3;
    private static final double[][] PLACES = {{-1.6, -2.2}, {1.6, -2.2}, {-2.6, -3.8}, {2.6, -3.8}, {0, -4.2}, {0, -5.6}, {-1.5, -5.4}, {1.5, -5.4},
            {-3.4, -5.6}, {3.4, -5.6}, {-0.9, -7}, {0.9, -7}, {-2.5, -7.2}, {2.5, -7.2}, {-4.2, -7.4}, {4.2, -7.4}};

    private final HumanoidNpc self;
    private final ServerPlayer leader;
    private final int place;
    private final BooleanSupplier holds;
    private int repath;
    /** Thoughts left to find some room, and until it is worth looking for it again. */
    private int spreading;
    private int content;
    private double nearest;
    private int astray;
    private int upstairs;

    FollowGoal(HumanoidNpc self, ServerPlayer leader, int place, BooleanSupplier holds) {
        this.self = self;
        this.leader = leader;
        this.place = place;
        this.holds = holds;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!leader.isAlive() || holds.getAsBoolean()) {
            return false;
        }
        if (away() > 3.2) {
            return true;
        }
        if (--content <= 0 && isCrowded()) {
            spreading = SPREAD;
            return true;
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (!leader.isAlive() || holds.getAsBoolean()) {
            return false;
        }
        if (spreading > 0) {
            return --spreading > 0 && (self.position().distanceTo(spot()) > 0.7 || away() > 3.2);
        }
        return away() > 1.1;
    }

    @Override
    public void start() {
        repath = 0;
        nearest = Double.MAX_VALUE;
        astray = 0;
    }

    @Override
    public void stop() {
        self.getNavigation().stop();
        spreading = 0;
        content = CONTENT;
    }

    /** Whether somebody else who follows stands so close that neither can be spoken to. Whoever came later gives way. */
    private boolean isCrowded() {
        return !self.level().getEntitiesOfClass(HumanoidNpc.class, self.getBoundingBox().inflate(ROOM), n -> n != self && n.getId() < self.getId()
                && n.purpose() instanceof Retinue.Comrade c && c.leader() == leader && n.position().distanceTo(self.position()) < ROOM).isEmpty();
    }

    private Vec3 spot() {
        double yaw = Math.toRadians(leader.yBodyRot);
        double[] p = PLACES[place % PLACES.length].clone();
        if (self.isPassenger()) {
            // A horse takes up more of the road.
            p[0] *= 1.7;
            p[1] *= 1.8;
        }
        return leader.position().add(-Math.sin(yaw) * p[1] + Math.cos(yaw) * p[0], 0, Math.cos(yaw) * p[1] + Math.sin(yaw) * p[0]);
    }

    private double away() {
        return Math.min(self.position().distanceTo(spot()), Math.max(0, self.position().distanceTo(leader.position()) - 1.6));
    }

    @Override
    public void tick() {
        double d = self.position().distanceTo(leader.position());
        if (d < nearest - 0.5) {
            nearest = d;
            astray = 0;
        }
        upstairs = Math.abs(self.getY() - leader.getY()) < FLOOR ? 0 : upstairs + 1;
        if (d > CATCH_UP || upstairs > UPSTAIRS || self.getNavigation().isStuck() && d > 12 || ++astray > LOST && spreading <= 0) {
            appear((ServerLevel) self.level(), self, leader);
            nearest = Double.MAX_VALUE;
            astray = 0;
            upstairs = 0;
            return;
        }
        if (--repath <= 0) {
            repath = 8;
            Vec3 at = spot();
            double pace = self.isPassenger() ? away() > 7 ? 2.1 : away() > 3 ? 1.5 : 1 : away() > 9 || leader.isSprinting() ? 1.42 : away() > 4 ? 1.1 : 0.85;
            if (!self.getNavigation().moveTo(at.x, at.y, at.z, 1, pace) && !self.getNavigation().moveTo(leader, 2, pace) && d > 14) {
                appear((ServerLevel) self.level(), self, leader);
            }
        }
    }

    /** Puts somebody on free ground behind the leader, out of their sight if there is such a place. */
    static boolean appear(ServerLevel level, HumanoidNpc who, ServerPlayer leader) {
        double yaw = Math.toRadians(leader.getYRot());
        Entity moved = who.getVehicle() == null ? who : who.getVehicle();
        for (int i = 0; i < 40; i++) {
            double a = yaw + Math.PI + (who.getRandom().nextDouble() - 0.5) * (1.2 + i * 0.12);
            double r = 3 + who.getRandom().nextDouble() * 5;
            BlockPos p = BlockPos.containing(leader.getX() - Math.sin(a) * r, leader.getY(), leader.getZ() + Math.cos(a) * r);
            for (int dy = 2; dy >= -3; dy--) {
                BlockPos q = p.above(dy);
                if (level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP)
                        && level.noCollision(moved, moved.getDimensions(moved.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(q)))
                        && level.getFluidState(q).isEmpty()) {
                    moved.snapTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5, leader.getYRot(), 0);
                    who.getNavigation().stop();
                    return true;
                }
            }
        }
        return false;
    }
}
