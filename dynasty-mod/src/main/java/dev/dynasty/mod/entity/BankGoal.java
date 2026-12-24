package dev.dynasty.mod.entity;

import dev.dynasty.combat.Role.Side;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Climbs out of water that no path leads out of. The bank of a moat is higher than a mob can step from the water, so
 * that whoever fell in would float there for good.
 */
final class BankGoal extends Goal {
    private static final int LOOK = 20;
    /** Whoever does not get this many blocks further in so many ticks is stuck; others may be swimming across on purpose. */
    private static final double HEADWAY = 1;
    private static final int STUCK = 40;
    private static final int FAR = 8;
    /** Blocks between the water's surface and a bank somebody can pull themselves up to. */
    private static final int HIGH = 2;
    /** Ticks until another bank is looked for. */
    private static final int PATIENCE = 120;
    private static final double SWIM = 0.9;
    private static final double PULL = 0.3;
    private static final double PUSH = 0.12;

    private final HumanoidNpc self;
    private BlockPos bank;
    private Vec3 mark = Vec3.ZERO;
    private int since;
    private int look;
    private int left;

    /** @param self who */
    BankGoal(HumanoidNpc self) {
        this.self = self;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (self.onGround() && !self.isInWater() || self.position().subtract(mark).horizontalDistance() > HEADWAY) {
            mark = self.position();
            since = self.tickCount;
            return false;
        }
        // Whoever treads water bobs out of it now and then, and is no less stuck for that.
        if (!self.isInWater() || self.tickCount - since < STUCK || --look > 0) {
            return false;
        }
        look = reducedTickDelay(LOOK);
        if (self.isPassenger() || self.service() != null || self.rest() != Rest.STAND || self.role().side() == Side.DROWNED || isUnderWay()) {
            return false;
        }
        bank = nearest();
        return bank != null;
    }

    /** Whether they swim somewhere they can get to. */
    private boolean isUnderWay() {
        Path way = self.getNavigation().getPath();
        return way != null && !way.isDone() && way.canReach();
    }

    @Override
    public boolean canContinueToUse() {
        return left > 0 && !(self.onGround() && !self.isInWater());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        left = PATIENCE;
        self.getNavigation().stop();
    }

    @Override
    public void stop() {
        bank = null;
        since = self.tickCount;
        self.getNavigation().stop();
    }

    @Override
    public void tick() {
        left--;
        Vec3 to = Vec3.atBottomCenterOf(bank).subtract(self.position());
        double d = to.horizontalDistance();
        self.getMoveControl().setWantedPosition(bank.getX() + 0.5, bank.getY(), bank.getZ() + 0.5, SWIM);
        if (d < 1.6 && d > 0.05 && to.y > -0.1) {
            // Hands on the edge, and up. Once up, their own weight must set them down, or they would never stand on the bank.
            self.setDeltaMovement(to.x / d * PUSH, to.y > 0 ? PULL : Math.min(0, self.getDeltaMovement().y), to.z / d * PUSH);
        }
    }

    private BlockPos nearest() {
        Level level = self.level();
        BlockPos from = self.blockPosition();
        int surface = from.getY();
        while (level.getFluidState(new BlockPos(from.getX(), surface + 1, from.getZ())).isSource() && surface < from.getY() + FAR) {
            surface++;
        }
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(from.getX() - FAR, surface, from.getZ() - FAR, from.getX() + FAR, surface + HIGH, from.getZ() + FAR)) {
            double d = Vec3.atBottomCenterOf(p).subtract(self.position()).horizontalDistanceSqr();
            if (d < least && isBank(level, p, surface)) {
                least = d;
                best = p.immutable();
            }
        }
        return best;
    }

    private static boolean isBank(Level level, BlockPos p, int surface) {
        if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) || !isFree(level, p) || !isFree(level, p.above())) {
            return false;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos beside = p.relative(d);
            if (!level.getFluidState(beside.atY(surface)).isEmpty() && isFree(level, beside) && isFree(level, beside.above())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFree(Level level, BlockPos p) {
        return level.getFluidState(p).isEmpty() && level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }
}
