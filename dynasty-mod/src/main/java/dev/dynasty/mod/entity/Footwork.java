package dev.dynasty.mod.entity;

import net.minecraft.world.entity.ai.control.MoveControl;

/** Lets a mob step in any direction at an exact speed while it keeps its eyes on the enemy. */
final class Footwork extends MoveControl<HumanoidNpc> {
    /** On ordinary ground a mob ends up this many times faster than its speed value. */
    private static final double GAIN = 2.16;

    /**
     * On a path the game counts a mob's speed twice, once as push and once as stride.
     *
     * @param blocks blocks per tick
     * @param speed the mob's speed value
     * @return the pace to give the navigation for that
     */
    static double pace(double blocks, double speed) {
        return Math.sqrt(blocks / GAIN) / speed;
    }

    private boolean stepping;
    private float forward;
    private float left;
    private float speed;

    Footwork(HumanoidNpc mob) {
        super(mob);
    }

    /**
     * Steps during this tick.
     *
     * @param forward share ahead
     * @param left share to the left
     * @param blocks blocks per tick at full share
     */
    void step(double forward, double left, double blocks) {
        double n = Math.max(1, Math.hypot(forward, left));
        this.stepping = true;
        this.forward = (float) (forward / n);
        this.left = (float) (left / n);
        this.speed = (float) (blocks / GAIN);
        this.operation = Operation.WAIT;
    }

    @Override
    public void tick() {
        if (!stepping) {
            super.tick();
            return;
        }
        stepping = false;
        mob.setSpeed(speed);
        mob.setZza(forward);
        mob.setXxa(left);
    }
}
