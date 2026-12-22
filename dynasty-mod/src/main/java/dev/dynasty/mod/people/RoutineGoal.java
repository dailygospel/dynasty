package dev.dynasty.mod.people;

import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.people.Stop.Rest;
import dev.dynasty.terrain.people.Stop;
import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * Goes where a daily routine wants somebody to be, and does there what is to be done. Whoever cannot find the way is put
 * where they belong as soon as nobody is looking.
 */
public final class RoutineGoal extends Goal {
    private static final int LOOK_UP = 40;
    /** Ticks without getting closer until somebody counts as stuck. */
    private static final int PATIENCE = 160;

    private final HumanoidNpc self;
    private final Supplier<Stop> routine;
    private Stop stop;
    private boolean settled;
    private int next;
    private int repath;
    private int stuck;
    private double closest;

    /**
     * @param self who
     * @param routine tells where to be now
     */
    public RoutineGoal(HumanoidNpc self, Supplier<Stop> routine) {
        this.self = self;
        this.routine = routine;
        setFlags(EnumSet.of(Flag.MOVE));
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
        settled = false;
        stop = null;
        next = 0;
    }

    @Override
    public void stop() {
        // Whoever has to fight gets up first.
        if (self.partner() == null) {
            rise();
        }
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) self.level();
        if (--next <= 0) {
            next = LOOK_UP + self.getRandom().nextInt(LOOK_UP);
            Stop now = routine.get();
            if (!now.equals(stop)) {
                if (stop != null) {
                    rise();
                }
                stop = now;
                settled = false;
                closest = Double.MAX_VALUE;
                stuck = 0;
                repath = 0;
            }
        }
        if (settled) {
            hold(level);
            return;
        }
        Vec3 at = Footing.on(level, stop.spot());
        Spot walkTo = stop.ladder().orElse(stop.spot());
        Vec3 goal = stop.ladder().isPresent() ? Footing.on(level, walkTo) : at;
        double d = Math.hypot(self.getX() - goal.x, self.getZ() - goal.z);
        if (d < (stop.rest() == Rest.STAND && stop.ladder().isEmpty() ? 0.7 : 1.9) && Math.abs(self.getY() - goal.y) < 1.6) {
            settle(at);
            return;
        }
        if (d < closest - 0.3) {
            closest = d;
            stuck = 0;
        } else if (++stuck > PATIENCE && Footing.unseen(level, self.position()) && Footing.unseen(level, at)) {
            settle(at);
            return;
        }
        if (--repath <= 0 || self.getNavigation().isDone()) {
            repath = 30 + self.getRandom().nextInt(20);
            Vec3 leg = d > 40 ? self.position().lerp(goal, 36 / d) : goal;
            BlockPos to = d > 40 ? Footing.ground(level, (int) Math.floor(leg.x), (int) Math.floor(leg.z)) : BlockPos.containing(goal);
            self.getNavigation().moveTo(self.getNavigation().createPath(to, 0, 60), 0.62);
        }
    }

    private void settle(Vec3 at) {
        self.getNavigation().stop();
        settled = true;
        self.setDeltaMovement(Vec3.ZERO);
        self.snapTo(at.x, at.y, at.z, stop.spot().yaw(), 0);
        self.setYBodyRot(stop.spot().yaw());
        self.setYHeadRot(stop.spot().yaw());
        self.pose(stop.clip(), stop.rest());
    }

    private void hold(ServerLevel level) {
        if (stop.rest() != Rest.STAND) {
            Vec3 at = Footing.on(level, stop.spot());
            self.setPos(at.x, at.y, at.z);
            self.setDeltaMovement(Vec3.ZERO);
        } else if (self.position().distanceToSqr(Footing.on(level, stop.spot())) > 2.5) {
            settled = false;
            return;
        }
        float yaw = stop.spot().yaw();
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        if (!stop.clip().isEmpty() && !stop.clip().equals("arms_crossed") && !stop.clip().equals("talk")) {
            self.setYHeadRot(yaw);
        }
    }

    private void rise() {
        boolean low = self.rest() != Rest.STAND;
        self.pose("", Rest.STAND);
        settled = false;
        if (low && self.level() instanceof ServerLevel level) {
            // Out of the chair or bed, onto the nearest free floor.
            BlockPos p = self.blockPosition();
            for (BlockPos q : BlockPos.withinManhattan(p, 2)) {
                if (level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()
                        && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP)) {
                    self.setPos(q.getX() + 0.5, q.getY(), q.getZ() + 0.5);
                    return;
                }
            }
        }
    }
}
