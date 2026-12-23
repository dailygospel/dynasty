package dev.dynasty.mod.war;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.battle.Motion;
import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Warhorse;
import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;

/** Lets the battle move somebody: where the feet go, where the eyes look, and around whatever stands in the way. */
final class BattleGoal extends Goal {
    private static final float TURN = 24;
    /** In the middle of a cut nobody turns fast, so that stepping aside works. */
    private static final float CUTTING_TURN = 4;
    /** Ways around something, in the order in which they are tried. */
    private static final double[] AROUND = {35, 65, 95, 130};

    private final HumanoidNpc self;
    private final Service service;
    /** On which side they went around the last obstacle, and for how many ticks they stay with it. */
    private int way = 1;
    private int keep;

    BattleGoal(HumanoidNpc self, Service service) {
        this.self = self;
        this.service = service;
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
        boolean fights = s.foe() != null && s.steady();
        if (self.isAggressive() != fights) {
            self.setAggressive(fights);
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
        if (self.getVehicle() instanceof Warhorse horse) {
            double heading = m.heading();
            double a = Math.toRadians(heading);
            if (v > 0.03 && !free(-Math.sin(a), Math.cos(a), horse.gait() > 0.2 ? 3.2 : 1.6)) {
                // A horse sees a tree coming and swings around it, whatever its rider had in mind.
                for (double turn : AROUND) {
                    double b = Math.toRadians(heading + turn * way);
                    if (free(-Math.sin(b), Math.cos(b), 2.4)) {
                        heading = horse.getYRot() + Math.clamp(Mth.wrapDegrees((float) (heading + turn * way) - horse.getYRot()), -9, 9);
                        v = Math.min(v, 0.3);
                        break;
                    }
                }
            }
            horse.drive(heading, v);
            return;
        }
        self.yBodyRot = self.getYRot();
        if (v < 1e-4) {
            self.feet(0, 0, 0);
            return;
        }
        double x = m.x() / v;
        double z = m.z() / v;
        if (keep > 0) {
            keep--;
        }
        if (v > 0.03 && !free(x, z, 0.95)) {
            if (keep == 0) {
                way = clearer(x, z);
                keep = 40;
            }
            for (double turn : AROUND) {
                double a = Math.toRadians(turn * way);
                double tx = x * Math.cos(a) - z * Math.sin(a);
                double tz = z * Math.cos(a) + x * Math.sin(a);
                if (free(tx, tz, 0.95)) {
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
        if (self.isInWater()) {
            self.getJumpControl().jump();
        }
        if (Combat.of(self).fighter().act() == Act.READY && v > 0.12 && self.horizontalCollision && self.onGround()) {
            self.getJumpControl().jump();
        }
    }

    /** The side on which an obstacle ends sooner. */
    private int clearer(double x, double z) {
        for (double turn : AROUND) {
            double a = Math.toRadians(turn);
            boolean one = free(x * Math.cos(a) - z * Math.sin(a), z * Math.cos(a) + x * Math.sin(a), 0.95);
            boolean two = free(x * Math.cos(a) + z * Math.sin(a), z * Math.cos(a) - x * Math.sin(a), 0.95);
            if (one != two) {
                return one ? 1 : -1;
            }
        }
        return way;
    }

    private boolean free(double x, double z, double far) {
        return service.battle().ground().passable(self.getX(), self.getY(), self.getZ(), self.getX() + x * far, self.getZ() + z * far);
    }
}
