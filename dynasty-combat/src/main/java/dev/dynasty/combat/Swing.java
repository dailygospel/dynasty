package dev.dynasty.combat;

import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import java.util.function.Consumer;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Follows a blade through the air. The path comes from the animation itself, in steps fine enough that nothing thinner than
 * an arm slips between two of them.
 */
public final class Swing {
    /** Everyone is drawn at this scale, like Minecraft's player. */
    public static final double SCALE = 0.9375;
    /** Steps per tick. */
    public static final int STEPS = 8;

    private static final double BLOCKS = SCALE / 16;
    /** Distance between the points followed along the blade. */
    private static final double SPACING = 0.12;

    private Swing() {
    }

    /**
     * Where the striking part of a weapon is.
     *
     * @param base end nearer the hand
     * @param tip far end
     */
    public record Blade(Vector3d base, Vector3d tip) {
        Vector3d at(double share) {
            return base.lerp(tip, share, new Vector3d());
        }
    }

    /**
     * How an attacker stands in the world.
     *
     * @param x feet
     * @param y feet
     * @param z feet
     * @param yaw degrees, Minecraft's way: 0 looks south
     * @param pitch degrees, positive down
     * @param size size relative to a grown human
     */
    public record Stand(double x, double y, double z, double yaw, double pitch, double size) {
    }

    /**
     * Finds the blade at one moment.
     *
     * @param move attack
     * @param seconds time in its animation
     * @param weapon what is held
     * @param stand where the attacker is
     * @return the blade in the world
     */
    public static Blade blade(Move move, double seconds, Weapon weapon, Stand stand) {
        return blade(move.clip().sample(seconds, new Pose()).aim((float) stand.pitch()), move.hand(), weapon, stand);
    }

    /**
     * Finds the blade held in a pose.
     *
     * @param pose pose, already aimed
     * @param fist the fist that strikes
     * @param weapon what is held
     * @param stand where the attacker is
     * @return the blade in the world
     */
    public static Blade blade(Pose pose, Bone fist, Weapon weapon, Stand stand) {
        Matrix4f hand = pose.transform(fist, new Matrix4f());
        return new Blade(place(hand, weapon.haft(), stand), place(hand, weapon.reach(), stand));
    }

    /** As {@link #blade(Pose, Bone, Weapon, Stand)}, but from the fist on: at close quarters hilt and shaft strike too. */
    static Blade striking(Pose pose, Bone fist, Weapon weapon, Stand stand) {
        Matrix4f hand = pose.transform(fist, new Matrix4f());
        return new Blade(place(hand, 0, stand), place(hand, weapon.reach(), stand));
    }

    /**
     * Finds a hand.
     *
     * @param pose pose of the body
     * @param fist which hand
     * @param stand where the body is
     * @return the palm in the world
     */
    public static Vector3d hand(Pose pose, Bone fist, Stand stand) {
        return place(pose.transform(fist, new Matrix4f()), 0.08, stand);
    }

    private static Vector3d place(Matrix4f hand, double along, Stand s) {
        // A weapon points straight out of the fist: ahead, when the arm hangs down.
        Vector3f p = hand.transformPosition(new Vector3f(0, 0, (float) (along / BLOCKS)));
        double yaw = Math.toRadians(s.yaw());
        double k = BLOCKS * s.size();
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        return new Vector3d(s.x() + k * (p.x * cos - p.z * sin), s.y() + k * p.y, s.z() + k * (p.x * sin + p.z * cos));
    }

    /**
     * Visits the positions of the part that strikes during the current tick, oldest first.
     *
     * @param fighter attacker, in the middle of a cut
     * @param stand where the attacker is
     * @param visitor receives each position
     */
    public static void path(Fighter fighter, Stand stand, Consumer<Blade> visitor) {
        Move move = fighter.move();
        Weapon weapon = fighter.loadout().weapon();
        Pose pose = new Pose();
        for (int i = 0; i <= STEPS; i++) {
            double t = (fighter.actTick() + i / (double) STEPS) / Move.TICKS;
            move.clip().sample(t, pose).aim((float) stand.pitch());
            visitor.accept(striking(pose, move.hand(), weapon, stand));
        }
    }

    /**
     * Whether a blade moving from one position to the next touches a box.
     *
     * @param from earlier position
     * @param to later position
     * @param target box
     * @param girth thickness of the blade
     * @return the first point of contact, or null
     */
    public static Vector3d contact(Blade from, Blade to, Box target, double girth) {
        double length = Math.max(from.base.distance(from.tip), to.base.distance(to.tip));
        int points = Math.max(1, (int) Math.ceil(length / SPACING));
        double best = Double.POSITIVE_INFINITY;
        Vector3d where = null;
        for (int i = 0; i <= points; i++) {
            double share = i / (double) points;
            Vector3d a = from.at(share);
            Vector3d b = to.at(share);
            double t = target.entry(a, b, girth);
            if (t < best) {
                best = t;
                where = a.lerp(b, t);
            }
        }
        return where;
    }
}
