package dev.dynasty.mod.crime;

import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.saga.Law;
import java.util.EnumSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;

/** A guard drops everything and goes after somebody who is wanted, to have a word with them. */
public final class ArrestGoal extends Goal {
    private static final double REACH = 2.9;
    private static final double PACE = 1.15;
    /** Blocks a way may lead around, through the door on the far side of a house for one. */
    private static final int AROUND = 60;
    private static final float THOROUGH = 4;
    /** From how far, and after how many ticks at the end of the way, a guard calls somebody out who cannot be reached. */
    private static final double CALL = 5;
    private static final int PATIENCE = 50;

    private final HumanoidNpc self;
    private ServerPlayer thief;
    private int look;
    private int repath;
    private int shut;

    /** @param self the guard */
    public ArrestGoal(HumanoidNpc self) {
        this.self = self;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (--look > 0) {
            return false;
        }
        look = reducedTickDelay(10);
        thief = Law.wanted(self);
        return thief != null;
    }

    @Override
    public boolean canContinueToUse() {
        return thief != null && self.tickCount % 10 != 0 || (thief = Law.wanted(self)) != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        repath = 0;
        shut = 0;
        self.getNavigation().setMaxVisitedNodesMultiplier(THOROUGH);
    }

    @Override
    public void stop() {
        thief = null;
        self.getNavigation().resetMaxVisitedNodesMultiplier();
        self.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (thief == null) {
            return;
        }
        self.getLookControl().setLookAt(thief, 30, 30);
        double d = self.distanceTo(thief);
        shut = d < CALL && self.getNavigation().isDone() ? shut + 1 : Math.max(0, shut - 1);
        if (d < REACH && self.getSensing().hasLineOfSight(thief) || shut > PATIENCE) {
            self.getNavigation().stop();
            Law.confront(self, thief);
        } else if (--repath <= 0) {
            repath = 10;
            self.getNavigation().moveTo(self.getNavigation().createPath(thief.blockPosition(), 1, AROUND), PACE);
        }
    }
}
