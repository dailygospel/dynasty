package dev.dynasty.mod.people;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Where a leader has been, and how they go. Whoever follows finds a way there, because somebody has walked it. */
final class Trail {
    /** Blocks between two footprints, and how many are remembered. */
    private static final double STEP = 1;
    private static final int LENGTH = 72;
    /** Farther than this in one tick is no step: they were taken somewhere else. */
    private static final double LEAP = 6;
    /** Share of what is new in the speed kept, since word of a player's steps comes irregularly. */
    private static final double FRESH = 0.2;
    /** Blocks per tick below which somebody stands, and degrees a tick by which the ranks behind them wheel about. */
    private static final double STILL = 0.02;
    private static final float WHEEL = 7;

    /** Newest last. */
    private final List<Vec3> steps = new ArrayList<>();
    /** How many footprints are forgotten. */
    private int gone;
    private Vec3 last;
    private Vec3 velocity = Vec3.ZERO;
    private float heading;
    private int still;

    /** Call it once a tick. @param leader who goes ahead */
    void tick(ServerPlayer leader) {
        Vec3 now = leader.position();
        if (last == null || last.distanceTo(now) > LEAP) {
            gone += steps.size();
            steps.clear();
            velocity = Vec3.ZERO;
            heading = leader.getYRot();
            last = now;
        }
        velocity = velocity.lerp(new Vec3(now.x - last.x, 0, now.z - last.z), FRESH);
        last = now;
        boolean stands = velocity.length() < STILL;
        still = stands ? still + 1 : 0;
        if (!stands) {
            float way = (float) Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
            heading += Math.clamp(Mth.wrapDegrees(way - heading), -WHEEL, WHEEL);
        }
        boolean firm = leader.onGround() || leader.isPassenger() || leader.isInWater();
        if (firm && (steps.isEmpty() || steps.getLast().distanceTo(now) >= STEP)) {
            steps.add(now);
            if (steps.size() > LENGTH) {
                steps.removeFirst();
                gone++;
            }
        }
    }

    /** @return footprints, the newest last */
    List<Vec3> steps() {
        return steps;
    }

    /** @return number of the oldest footprint, counted from the first there ever was */
    int oldest() {
        return gone;
    }

    /** @return blocks per tick */
    Vec3 velocity() {
        return velocity;
    }

    /** @return degrees; where they went last, and not where they look */
    float heading() {
        return heading;
    }

    /** @return for how many ticks they have stood */
    int still() {
        return still;
    }
}
