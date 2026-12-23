package dev.dynasty.mod.war;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * The way out for somebody who has got stuck. Soldiers walk straight at what they want and around small things as they come
 * to them, which costs next to nothing; only whoever does not get on that way looks for a path, as everybody else in the
 * world does.
 */
final class Detour {
    /** Ticks after which one looks back at how far one has come. */
    private static final int LOOK = 14;
    /** Whoever has come less than this share of the way they walked is stuck. */
    private static final double SHARE = 0.3;
    /** Less than this is standing, not walking. */
    private static final double LEAST = 0.45;
    /** Ticks after which a path is given up, however far it still goes. */
    private static final int PATIENCE = 160;
    /** Ticks between two looks for a path; they double each time if nothing comes of it. */
    private static final int PAUSE = 12;
    private static final int LONGEST = 96;
    /** Ticks without getting on after which one climbs, rather than to go on looking. */
    private static final int ENOUGH = 60;
    /** Blocks that count as having got away. */
    private static final double AWAY = 5;

    private Path path;
    private int left;
    private int clock;
    private double wanted;
    private Vec3 since;
    private boolean stuck;
    /** Ticks since they last got on. */
    private int held;
    private int wait;
    private int pause = PAUSE;
    /** How often they have looked without getting away. */
    private int tries;
    private Vec3 last;

    /**
     * Keeps an eye on how somebody gets on.
     *
     * @param body whose feet or hooves they are
     * @param v blocks they want to go this tick
     */
    void watch(Mob body, double v) {
        if (wait > 0) {
            wait--;
        }
        if (since == null) {
            since = body.position();
        }
        wanted += v;
        if (++clock < LOOK) {
            return;
        }
        double came = Math.hypot(body.getX() - since.x, body.getZ() - since.z);
        stuck = wanted > LEAST && came < SHARE * wanted;
        held = stuck ? held + LOOK : Math.max(0, held - LOOK);
        since = body.position();
        wanted = 0;
        clock = 0;
        if (last != null && last.distanceTo(since) > AWAY) {
            last = null;
            pause = PAUSE;
            tries = 0;
        }
    }

    /** @return whether they do not get on, and it is time to do something about it */
    boolean isDue() {
        return stuck && wait == 0;
    }

    /** @return degrees to turn from where they want to go: whoever has looked there in vain looks to the left, then to the right */
    double aside() {
        return tries % 3 == 0 ? 0 : tries % 3 == 1 ? 70 : -70;
    }

    /** @return whether they have tried for so long that any way will do */
    boolean isDesperate() {
        return held >= ENOUGH;
    }

    /**
     * Looks for a path.
     *
     * @param body whose feet or hooves they are
     * @param to where they want to go
     */
    void look(Mob body, BlockPos to) {
        path = body.getNavigation().createPath(to, 1);
        left = PATIENCE;
        stuck = false;
        wait = pause;
        pause = Math.min(LONGEST, pause * 2);
        tries++;
        last = body.position();
        if (path != null && !path.isDone()) {
            path.advance();
        }
    }

    /**
     * @param body whose feet or hooves they are
     * @return the next place on the path; null if they are on none
     */
    Vec3 next(Mob body) {
        if (path == null) {
            return null;
        }
        double near = 0.35 + body.getBbWidth() * 0.4;
        while (!path.isDone()) {
            Vec3 at = path.getNextEntityPos(body);
            if (Math.hypot(at.x - body.getX(), at.z - body.getZ()) > near || Math.abs(at.y - body.getY()) > 1.3) {
                break;
            }
            path.advance();
        }
        if (--left <= 0 || path.isDone() || stuck) {
            path = null;
            return null;
        }
        return path.getNextEntityPos(body);
    }
}
