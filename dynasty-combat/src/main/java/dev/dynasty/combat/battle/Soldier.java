package dev.dynasty.combat.battle;

import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Role;
import dev.dynasty.combat.brain.Brain;
import dev.dynasty.combat.brain.Steps;
import dev.dynasty.combat.mounted.Steed;
import java.util.random.RandomGenerator;

/**
 * Somebody on a battlefield. The world keeps {@link #stand}, {@link #harm} and {@link #fall} up to date; the
 * {@link Field} decides where they go and whom they fight, and the world reads it back as a {@link Motion}.
 */
public final class Soldier {
    /** Ticks a shield stays up after an arrow came close. */
    static final int COVER = 45;

    private final int id;
    private final int side;
    private final Arm arm;
    private final int tier;
    private final double pace;
    private final Fighter fighter;
    final Brain brain;
    private final boolean played;

    // Body, as the world last reported it.
    double x;
    double y;
    double z;
    double yaw;
    double vx;
    double vz;
    private double health = 1;
    private boolean up = true;
    Steed steed;
    /** Blocks per tick a horse makes along its own heading. */
    double gait;
    /** Where the horse looks; the rider may look elsewhere. */
    double heading;

    // Mind.
    Group group;
    double right;
    double back;
    Soldier foe;
    boolean turn;
    boolean clear;
    double nerve;
    /** What sort of day it is for their side, see {@link Force#spirit}. */
    private double spirit = 1;
    final double calm;
    boolean broken;
    int brokenFor;
    int cover;
    int suitors;
    int arrows;
    int seed;
    Steps steps = Steps.NONE;
    // In the saddle.
    double overX;
    double overZ;
    int wheel;
    int pressed;
    Soldier ridden;
    // At a wall.
    /** Whether they stand on top of it. */
    boolean deck;
    /** Whether their post is up there. */
    boolean wall;
    /** Blocks east and south of the place that is theirs alone; null if they stand in line with their group. */
    double[] post;
    /** What they push or carry, and which place at it is theirs. */
    Works.Engine duty;
    int seat;
    /** The way in they have chosen. */
    Works.Passage via;
    /** What they climb, how far they are, 0 at the foot, and whether they go up. */
    Works.Passage on;
    double climbed;
    boolean rising;
    double[] hoist;
    boolean landed;

    /**
     * @param id any number that nobody else on the field has
     * @param side 0 or 1
     * @param role kind of fighter
     * @param fighter their arms
     * @param tier how much of a soldier they are, 1 to 3
     * @param random dice
     */
    public Soldier(int id, int side, Role role, Fighter fighter, int tier, RandomGenerator random) {
        this.id = id;
        this.side = side;
        this.arm = Arm.of(role);
        this.tier = tier;
        this.pace = role.speed() * 0.95;
        this.fighter = fighter;
        this.brain = new Brain(fighter, role.temper(), random);
        this.steed = role.steed().orElse(null);
        this.played = false;
        this.calm = 52 + 14 * tier;
        this.nerve = calm;
        this.arrows = steed != null ? 22 : 30;
        this.seed = random.nextInt(1 << 16);
        brain.range(Field.VOLLEY);
    }

    /**
     * Somebody who plays: they are fought like anybody else but need no telling.
     *
     * @param id any number that nobody else on the field has
     * @param side 0 or 1
     * @param fighter their arms
     */
    public Soldier(int id, int side, Fighter fighter) {
        this.id = id;
        this.side = side;
        this.arm = Arm.FOOT;
        this.tier = 3;
        this.pace = 0.2;
        this.fighter = fighter;
        this.brain = null;
        this.played = true;
        this.calm = 1000;
        this.nerve = calm;
    }

    // ---- what the world reports

    /**
     * @param px blocks east
     * @param py height of the feet
     * @param pz blocks south
     * @param look where they look, degrees
     */
    public void stand(double px, double py, double pz, double look) {
        vx = px - x;
        vz = pz - z;
        x = px;
        y = py;
        z = pz;
        yaw = look;
    }

    /**
     * @param left share of their health that is left
     * @param missile whether it was an arrow
     */
    public void harm(double left, boolean missile) {
        double lost = Math.max(0, health - left);
        health = left;
        shake(lost * 26);
        if (missile && group != null) {
            group.shotAt(this);
        }
    }

    /** An arrow left their bow. Nobody carries more than a quiver. */
    public void loosed() {
        arrows--;
    }

    /** They are out of the fight: dead, or carried off. */
    public void fall() {
        up = false;
    }

    /**
     * Their horse is gone, or they got into a saddle.
     *
     * @param horse what they ride now; null if they stand on their own feet
     */
    public void mount(Steed horse) {
        steed = horse;
        gait = 0;
    }

    /**
     * @param speed blocks per tick their horse makes along its own heading
     * @param way where it looks, degrees
     */
    public void ride(double speed, double way) {
        gait = speed;
        heading = way;
    }

    /** @param day what sort of day it is for their side, see {@link Force#spirit} */
    void cheer(double day) {
        spirit = day;
        if (brain != null) {
            brain.cheer(day);
        }
    }

    /** Something came down on them that frightens anybody: a horse, a spell, the fall of their banner. @param amount how much */
    public void shake(double amount) {
        nerve -= amount / spirit;
    }

    // ---- what anybody may ask

    /** @return a number nobody else on the field has */
    public int id() {
        return id;
    }

    /** @return 0 or 1 */
    public int side() {
        return side;
    }

    /** @return how they fight now: a rider who lost the horse is on foot like everybody else */
    public Arm arm() {
        return arm == Arm.HORSE && steed == null ? Arm.FOOT : arm;
    }

    /** @return how they fought when they came */
    Arm trained() {
        return arm;
    }

    /** @return how much of a soldier they are, 1 to 3 */
    public int tier() {
        return tier;
    }

    /** @return blocks per tick at a walk */
    double pace() {
        return pace;
    }

    /** @return their arms */
    public Fighter fighter() {
        return fighter;
    }

    /** @return whether somebody plays them */
    public boolean played() {
        return played;
    }

    /** @return whether they are still in it, be it running away */
    public boolean up() {
        return up;
    }

    /** @return whether they still fight */
    public boolean steady() {
        return up && !broken;
    }

    /** @return whether their nerve has gone and they run */
    public boolean broken() {
        return broken;
    }

    /** @return whom they fight; null if nobody is near */
    public Soldier foe() {
        return foe;
    }

    /** @return their group; null for players */
    public Group group() {
        return group;
    }

    /** @return what they ride; null on foot */
    public Steed steed() {
        return steed;
    }

    /** @return courage left, about 60 at the start; whoever has none runs */
    public double nerve() {
        return nerve;
    }

    /** @return share of health left */
    public double health() {
        return health;
    }

    /** @return whether they stand on top of a wall */
    public boolean aloft() {
        return deck;
    }

    /** @return whether they are on a ladder at the moment */
    public boolean climbs() {
        return on != null;
    }

    /** @return what they push or carry; null if they have their hands free */
    public Works.Engine duty() {
        return duty;
    }

    /**
     * Where a ladder holds them. The body has to be put there, however it would rather fall.
     *
     * @return blocks east, height and blocks south; null if they stand on their own feet
     */
    public double[] hoist() {
        double[] at = hoist;
        if (landed) {
            landed = false;
            hoist = null;
        }
        return at;
    }

    /** @return blocks east of where they are to stand: their post, or their place in their group */
    public double placeX() {
        return post != null ? post[0] : group.placeX(this);
    }

    /** @return blocks south of where they are to stand */
    public double placeZ() {
        return post != null ? post[1] : group.placeZ(this);
    }

    /** @return blocks per tick their horse makes along its own heading */
    public double gait() {
        return gait;
    }

    /** @return where their horse looks, degrees */
    public double heading() {
        return heading;
    }

    /** @return blocks east */
    public double x() {
        return x;
    }

    /** @return blocks south */
    public double z() {
        return z;
    }

    double distance(double px, double pz) {
        return Math.hypot(px - x, pz - z);
    }

    double distance(Soldier o) {
        return Math.hypot(o.x - x, o.z - z);
    }

    /** Degrees between where they look and where somebody stands. */
    double angle(double px, double pz) {
        return Math.abs(Math.IEEEremainder(Field.yaw(px - x, pz - z) - yaw, 360));
    }

    @Override
    public String toString() {
        return "soldier " + id + " of side " + side + " (" + arm + ", tier " + tier + ")";
    }
}
