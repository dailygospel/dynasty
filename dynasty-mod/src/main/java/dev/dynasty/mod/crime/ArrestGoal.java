package dev.dynasty.mod.crime;

import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Townsfolk.Neighbour;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.mod.worldgen.Cellars;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

/** A guard drops everything and goes after somebody who is wanted, to have a word with them. Out of sight, the guard looks for them where they were last seen. */
public final class ArrestGoal extends Goal {
    private static final double REACH = 2.9;
    /** Blocks per tick: a little more than somebody who runs, or nobody would ever be caught. */
    public static final double RUN = 0.3;
    /** Blocks per tick close behind somebody, and while looking about. */
    private static final double WALK = 0.2;
    /** Farther away than this one goes in legs. */
    private static final double LEG = 40;
    /** How far around the last place one looks. */
    private static final int ABOUT = 12;
    /** Blocks a way may lead around, through the door on the far side of a house for one. */
    private static final int AROUND = 60;
    private static final float THOROUGH = 4;
    /** From how far, and after how many ticks at the end of the way, a guard calls somebody out who cannot be reached. */
    private static final double CALL = 5;
    private static final int PATIENCE = 50;

    private final HumanoidNpc self;
    private ServerPlayer thief;
    private int look;
    private int again;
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
        again = look;
        thief = Law.wanted(self);
        return thief != null;
    }

    @Override
    public boolean canContinueToUse() {
        // Counted here: Minecraft asks one half of all creatures on even ticks only and the other half on odd ones.
        if (thief == null || --again <= 0) {
            again = reducedTickDelay(10);
            thief = Law.wanted(self);
        }
        return thief != null;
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
        if (!Law.knows(self, thief)) {
            search();
            return;
        }
        self.getLookControl().setLookAt(thief, 30, 30);
        double d = self.distanceTo(thief);
        shut = d < CALL && self.getNavigation().isDone() ? shut + 1 : Math.max(0, shut - 1);
        if (d < REACH && self.getSensing().hasLineOfSight(thief) || d < CALL && shut > PATIENCE) {
            self.getNavigation().stop();
            Law.confront(self, thief);
        } else if (--repath <= 0) {
            repath = 10;
            towards(thief.position(), d > 5 ? RUN : WALK);
        }
    }

    /** To the last place first, and from there to one corner after the other. */
    private void search() {
        shut = 0;
        if (--repath > 0 && !self.getNavigation().isDone()) {
            return;
        }
        Vec3 last = Law.last(thief);
        if (Math.hypot(self.getX() - last.x, self.getZ() - last.z) > ABOUT) {
            repath = 20;
            towards(last, RUN);
            return;
        }
        repath = 80;
        Vec3 to = LandRandomPos.getPos(self, ABOUT, 5);
        if (to != null && to.distanceTo(last) < ABOUT * 1.5) {
            self.getNavigation().moveTo(to.x, to.y, to.z, self.pace(WALK));
            self.getLookControl().setLookAt(to.x, to.y + 1.6, to.z);
        } else {
            repath = 5;
        }
    }

    private void towards(Vec3 to, double blocks) {
        BlockPos stair = self.purpose() instanceof Neighbour b ? Cellars.by(b.home(), self.position(), to).orElse(null) : null;
        if (stair != null) {
            to = Vec3.atBottomCenterOf(stair);
        }
        double d = Math.hypot(self.getX() - to.x, self.getZ() - to.z);
        BlockPos at = BlockPos.containing(to);
        if (d > LEG) {
            Vec3 leg = self.position().lerp(to, (LEG - 4) / d);
            at = Footing.ground((ServerLevel) self.level(), (int) Math.floor(leg.x), (int) Math.floor(leg.z));
        }
        self.getNavigation().moveTo(self.getNavigation().createPath(at, 1, AROUND), self.pace(blocks));
    }
}
