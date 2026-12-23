package dev.dynasty.mod.people;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Keeps up with a place that moves, such as somebody's own in a column on the road. */
public final class MarchGoal extends Goal {
    private final HumanoidNpc self;
    private final Supplier<Vec3> place;
    private final BooleanSupplier on;
    private int repath;

    /**
     * @param self who walks
     * @param place where they ought to be just now; how high does not matter
     * @param on whether they are to walk at all
     */
    public MarchGoal(HumanoidNpc self, Supplier<Vec3> place, BooleanSupplier on) {
        this.self = self;
        this.place = place;
        this.on = on;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return on.getAsBoolean();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (--repath > 0) {
            return;
        }
        repath = 15;
        Vec3 to = place.get();
        if (to == null) {
            return;
        }
        BlockPos g = Footing.ground(CampaignManager.campaign().level(), (int) Math.floor(to.x), (int) Math.floor(to.z));
        double d = Math.hypot(g.getX() - self.getX(), g.getZ() - self.getZ());
        if (d > 2) {
            self.getNavigation().moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, d > 12 ? 1.25 : 0.8);
        }
    }

    /**
     * A place in a column.
     *
     * @param at where its head is, and which way it goes: x, z, heading x, z
     * @param back blocks behind the head
     * @param side blocks beside its middle
     * @return the place
     */
    public static Vec3 file(double[] at, double back, double side) {
        return new Vec3(at[0] - at[2] * back - at[3] * side, 0, at[1] - at[3] * back + at[2] * side);
    }
}
