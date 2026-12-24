package dev.dynasty.mod.mount;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Wild horses stay together: one that has strayed from the others goes back to them. */
final class HerdGoal extends Goal {
    private static final double SIGHT = 28;
    private static final double STRAYED = 9;

    private final Warhorse horse;
    private Vec3 middle;

    HerdGoal(Warhorse horse) {
        this.horse = horse;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (horse.isVehicle() || horse.getRandom().nextInt(reducedTickDelay(80)) != 0) {
            return false;
        }
        List<Warhorse> herd = horse.level().getEntitiesOfClass(Warhorse.class, horse.getBoundingBox().inflate(SIGHT, 10, SIGHT), h -> h != horse && h.isWild() && h.isAlive());
        if (herd.isEmpty()) {
            return false;
        }
        middle = herd.stream().map(Warhorse::position).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / herd.size());
        return middle.distanceTo(horse.position()) > STRAYED;
    }

    @Override
    public void start() {
        horse.getNavigation().moveTo(middle.x, middle.y, middle.z, 1);
    }

    @Override
    public boolean canContinueToUse() {
        return !horse.getNavigation().isDone() && !horse.isVehicle() && middle.distanceTo(horse.position()) > STRAYED / 2;
    }

    @Override
    public void stop() {
        horse.getNavigation().stop();
    }
}
