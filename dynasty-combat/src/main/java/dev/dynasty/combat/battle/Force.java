package dev.dynasty.combat.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/** One side of a battle: its groups on the field, those who still wait behind it, and whoever commands. */
public final class Force {
    /** How much a day differs from another, and what a marshal's skill does about it. */
    private static final double SWAY = 0.5;
    private static final double LEAD = 0.035;
    private static final int USUAL = 8;

    private final int side;
    private final double edgeX;
    private final double edgeZ;
    private final double faceX;
    private final double faceZ;
    private final Captain captain;
    private double spirit;
    private final List<Group> groups = new ArrayList<>();
    final List<Soldier> soldiers = new ArrayList<>();
    private int reserve;
    private int came;
    int lastWave = -Field.WAVE_PAUSE;
    int waves;
    boolean routed;
    int alone;

    Force(int side, double edgeX, double edgeZ, double faceX, double faceZ, int skill, double boldness, int reserve, RandomGenerator random) {
        this.side = side;
        this.edgeX = edgeX;
        this.edgeZ = edgeZ;
        this.faceX = faceX;
        this.faceZ = faceZ;
        this.captain = new Captain(this, skill, boldness, random.nextBoolean());
        this.spirit = Math.exp(SWAY * Math.clamp(random.nextGaussian(), -2, 2) + LEAD * (skill - USUAL));
        this.reserve = reserve;
        this.came = reserve;
    }

    void join(Soldier s, Group g) {
        if (!groups.contains(g)) {
            groups.add(g);
        }
        g.add(s);
        soldiers.add(s);
    }

    void enlist(int more) {
        came += more;
    }

    /**
     * Takes people from the reserve.
     *
     * @param most how many at most
     * @return how many there were
     */
    public int call(int most) {
        int n = Math.min(most, reserve);
        reserve -= n;
        return n;
    }

    /** @return 0 or 1 */
    public int side() {
        return side;
    }

    /** @return its groups, in the order in which they came */
    public List<Group> groups() {
        return Collections.unmodifiableList(groups);
    }

    /**
     * @param name what a group is called
     * @return the group; null if there is none
     */
    public Group group(String name) {
        for (Group g : groups) {
            if (g.name().equals(name)) {
                return g;
            }
        }
        return null;
    }

    /** @return everybody who set foot on the field, the fallen included */
    public List<Soldier> soldiers() {
        return Collections.unmodifiableList(soldiers);
    }

    /** @return people who wait behind the field */
    public int reserve() {
        return reserve;
    }

    /** @return everybody it brought, reserves included */
    public int came() {
        return came;
    }

    /** @return people on the field who still fight */
    public int steady() {
        int n = 0;
        for (Soldier s : soldiers) {
            n += s.steady() ? 1 : 0;
        }
        return n;
    }

    /** @return people on the field, whether they fight or run */
    public int present() {
        int n = 0;
        for (Soldier s : soldiers) {
            n += s.up() ? 1 : 0;
        }
        return n;
    }

    /** @return people on the field and behind it who still fight */
    public int standing() {
        return routed ? 0 : steady() + reserve;
    }

    /** @return whether it has given up */
    public boolean routed() {
        return routed;
    }

    /**
     * What sort of day it is for them. Some mornings everybody sings, some mornings the bread was mouldy and a raven sat on
     * the standard; and a good marshal makes something of either.
     *
     * @return how much their nerve holds, 1 on a day like any other
     */
    public double spirit() {
        return spirit;
    }

    /**
     * Somebody found the right words.
     *
     * @param by how much more their nerve holds from now on
     */
    public void hearten(double by) {
        spirit *= by;
        soldiers.forEach(s -> s.cheer(spirit));
    }

    /** @return whoever leads it */
    public Captain captain() {
        return captain;
    }

    /** @return blocks east of the middle of its own edge of the field, where its people come from and run to */
    public double edgeX() {
        return edgeX;
    }

    /** @return blocks south of it */
    public double edgeZ() {
        return edgeZ;
    }

    /** @return the way to the enemy, east */
    public double faceX() {
        return faceX;
    }

    /** @return the way to the enemy, south */
    public double faceZ() {
        return faceZ;
    }
}
