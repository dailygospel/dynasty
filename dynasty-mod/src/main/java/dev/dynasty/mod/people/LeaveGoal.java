package dev.dynasty.mod.people;

import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Walks away and is gone as soon as nobody looks. */
public final class LeaveGoal extends Goal {
    private static final int SOON = 100;
    private static final int LATEST = 900;

    private final HumanoidNpc self;
    private final Player from;
    private int age;

    /**
     * @param self who leaves
     * @param from whom they leave behind
     */
    public LeaveGoal(HumanoidNpc self, Player from) {
        this.self = self;
        this.from = from;
        setFlags(EnumSet.of(Flag.MOVE));
        self.setOpen(false);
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
    public void tick() {
        age++;
        if (self.getNavigation().isDone() && age % 10 == 1) {
            Vec3 to = DefaultRandomPos.getPosAway(self, 16, 7, from.position());
            if (to != null) {
                self.getNavigation().moveTo(to.x, to.y, to.z, 0.95);
            }
        }
        if (age > LATEST || age > SOON && Footing.unseen((ServerLevel) self.level(), self.position())) {
            self.discard();
        }
    }
}
