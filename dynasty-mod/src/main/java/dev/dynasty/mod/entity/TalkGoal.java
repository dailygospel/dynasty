package dev.dynasty.mod.entity;

import dev.dynasty.terrain.people.Stop.Rest;
import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/** Stands still and looks at whoever it talks to. */
final class TalkGoal extends Goal {
    private final HumanoidNpc self;
    private String clip = "";

    TalkGoal(HumanoidNpc self) {
        this.self = self;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return self.partner() != null && self.getTarget() == null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        self.getNavigation().stop();
        clip = self.pastime();
        if (self.rest() == Rest.LIE) {
            // Knocked up at night: sits up on the edge of the bed.
            self.pose("sit", Rest.SIT);
        } else if (self.rest() == Rest.STAND) {
            self.pose("", Rest.STAND);
        }
    }

    @Override
    public void stop() {
        if (self.rest() == Rest.STAND) {
            self.pose(clip, Rest.STAND);
        }
    }

    @Override
    public void tick() {
        Player p = self.partner();
        if (p == null) {
            return;
        }
        self.getLookControl().setLookAt(p, 30, 30);
        if (self.rest() == Rest.STAND) {
            float yaw = (float) Math.toDegrees(Math.atan2(-(p.getX() - self.getX()), p.getZ() - self.getZ()));
            float next = Mth.approachDegrees(self.getYRot(), yaw, 12);
            self.setYRot(next);
            self.yBodyRot = next;
        }
    }
}
