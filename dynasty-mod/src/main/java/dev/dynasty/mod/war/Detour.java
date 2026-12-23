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
    /** Looks back after which one asks the same of all of them: whoever walks up and down along a wall is stuck, too. */
    private static final int LOOKS = 6;
    /** Less than this is standing, not walking. */
    private static final double LEAST = 0.45;
    /** Ticks after which a path is given up, however far it still goes. */
    private static final int PATIENCE = 160;
    private static final int LONG_PATIENCE = 420;
    /** Blocks one may go around a house or along a wall, after a shorter way has led nowhere. */
    private static final float LONG = 60;
    /** Ticks between two looks for a path; they double each time if nothing comes of it. */
    private static final int PAUSE = 12;
    private static final int LONGEST = 96;
    /** Ticks without getting on after which one climbs, rather than to go on looking. */
    private static final int ENOUGH = 60;
    /** Blocks that count as having got away. */
    private static final double AWAY = 5;
    /** Looks after which one makes do with a place this near to one's own, and blocks that place may move meanwhile. */
    private static final int ENOUGH_LOOKS = 5;
    private static final double NEAR = 16;
    private static final double MOVED = 2.5;
    /** Blocks from one's place at which one is there, and blocks nearer to it that count. */
    private static final double THERE = 2;
    private static final double GAIN = 1.5;
    /** Ticks without coming nearer after which one looks for a way, and after which one stays. */
    private static final int WASTED = 100;
    private static final int ENOUGH_IDLE = 360;

    private Path path;
    private int left;
    private int clock;
    private double wanted;
    private Vec3 since;
    private int times;
    private double wantedAll;
    private Vec3 sinceAll;
    private boolean stuck;
    /** Ticks since something stood in the way that does not move by itself. */
    private int free = LOOKS * LOOK;
    /** Ticks since they last got on. */
    private int held;
    private int wait;
    private int pause = PAUSE;
    /** How often they have looked without getting away. */
    private int tries;
    private Vec3 last;
    /** The place they mean to reach, and how often they have looked for a way there. */
    private Vec3 aim;
    private int looked;
    /** How near they have come to it, and ticks since they last came nearer. */
    private double nearest;
    private int idle;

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
            sinceAll = since;
        }
        wanted += v;
        free = body.horizontalCollision ? 0 : free + 1;
        if (++clock < LOOK) {
            return;
        }
        double came = Math.hypot(body.getX() - since.x, body.getZ() - since.z);
        stuck = wanted > LEAST && came < SHARE * wanted;
        wantedAll += wanted;
        if (++times >= LOOKS) {
            stuck |= wantedAll > LOOKS * LEAST && Math.hypot(body.getX() - sinceAll.x, body.getZ() - sinceAll.z) < SHARE * wantedAll;
            sinceAll = body.position();
            wantedAll = 0;
            times = 0;
        }
        // Whoever waits behind their friends in a fight is not lost.
        stuck &= free < LOOKS * LOOK;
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

    /** A wall or a tree is in the way. */
    void meets() {
        free = 0;
    }

    /** @return whether they do not get on, and it is time to do something about it */
    boolean isDue() {
        return stuck && wait == 0;
    }

    /** @return degrees to turn from where they want to go: whoever has looked there twice in vain looks to the left, then to the right */
    double aside() {
        return tries % 4 < 2 ? 0 : tries % 4 == 2 ? 70 : -70;
    }

    /** @return whether they look farther than before, for a way around something large */
    boolean isLong() {
        return tries % 4 == 1;
    }

    /**
     * Whether somebody makes do with where they stand, because there is no way to their place: it may lie in a wall.
     *
     * @param body whose feet or hooves they are
     * @param x their place
     * @param z their place
     */
    boolean makesDo(Mob body, double x, double z) {
        double d = Math.hypot(body.getX() - x, body.getZ() - z);
        if (aim == null || Math.hypot(aim.x - x, aim.z - z) > MOVED) {
            aim = new Vec3(x, 0, z);
            looked = 0;
            nearest = d;
            idle = 0;
        }
        if (d < nearest - GAIN || d < THERE) {
            nearest = d;
            idle = 0;
        } else if (++idle > WASTED && path == null && free < WASTED) {
            // Riding up and down before a wall is getting on, but not getting there.
            stuck = true;
        }
        return d > THERE && d < NEAR && (looked >= ENOUGH_LOOKS && path == null || idle > ENOUGH_IDLE);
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
        boolean far = isLong();
        if (far) {
            body.getNavigation().setRequiredPathLength(LONG);
        }
        path = body.getNavigation().createPath(to, 1);
        if (far) {
            body.getNavigation().setRequiredPathLength(0);
        }
        left = far ? LONG_PATIENCE : PATIENCE;
        stuck = false;
        wait = pause;
        pause = Math.min(LONGEST, pause * 2);
        tries++;
        looked++;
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
