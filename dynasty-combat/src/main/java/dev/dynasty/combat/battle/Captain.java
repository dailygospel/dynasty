package dev.dynasty.combat.battle;

/**
 * Leads a side when nobody plays its commander, and those of its groups that a player leaves alone: walks up in good
 * order, lets the archers work, sends the foot in at the right moment and the riders around the end of the enemy's line.
 */
public final class Captain {
    /** What the group is called that whoever commands stands in. */
    public static final String LEADERS = "leaders";
    /** Everybody on foot who is no archer. */
    public static final String FOOT = "foot";
    /** Archers on foot. */
    public static final String BOWS = "bows";
    /** Riders. */
    public static final String HORSE = "horse";

    /** What the battle looks like from where the captain stands. */
    private enum Stage { APPROACH, SHOOT, CLASH }

    private static final double SHOOTING = 36;

    private final Force force;
    private final int skill;
    private final double boldness;
    private Stage stage = Stage.APPROACH;
    private int since;
    private boolean loosed;
    private int regroup;
    private final int hand;

    Captain(Force force, int skill, double boldness, boolean left) {
        this.hand = left ? 1 : -1;
        this.force = force;
        this.skill = skill;
        this.boldness = boldness;
    }

    /** @return the side of the line on which the riders stand: 1 for the left hand, -1 for the right */
    int hand() {
        return hand;
    }

    /** @return how well they lead, 0 to 20 */
    public int skill() {
        return skill;
    }

    void think(Field field, Force them) {
        since += 20;
        double[] enemy = middle(them, false);
        if (enemy == null) {
            for (Group g : force.groups()) {
                if (!g.commanded()) {
                    g.charge();
                }
            }
            return;
        }
        double[] own = middle(force, false);
        if (own == null) {
            return;
        }
        double dx = enemy[0] - own[0];
        double dz = enemy[1] - own[1];
        double d = Math.max(0.01, Math.hypot(dx, dz));
        // Their line does not swing round at every step of the enemy's.
        double fx = 0.5 * dx / d + 0.5 * force.faceX();
        double fz = 0.5 * dz / d + 0.5 * force.faceZ();
        double n = Math.hypot(fx, fz);
        if (n < 0.3) {
            fx = dx / d;
            fz = dz / d;
        } else {
            fx /= n;
            fz /= n;
        }
        double gap = nearest(them);
        int bows = count(force, Arm.BOW);
        int theirs = count(them, Arm.BOW);
        // Whoever shoots better can wait; whoever is shot at had better not.
        boolean patient = bows > theirs * 1.15 + 2;
        double wait = 20 * (patient ? 34 - 16 * boldness : bows > 3 && theirs > 3 ? 16 - 10 * boldness : 3);
        switch (stage) {
            case APPROACH -> {
                if (gap < SHOOTING) {
                    turn(Stage.SHOOT);
                }
            }
            case SHOOT -> {
                if (gap < 13 || since > wait && (bows > 3 || theirs > 3) || since > wait) {
                    turn(Stage.CLASH);
                }
            }
            case CLASH -> {
                // After a clash whoever is left gathers for the next.
                if (gap > 30 && since > 400) {
                    turn(Stage.APPROACH);
                    loosed = false;
                }
            }
        }
        boolean shields = shields();
        for (Group g : force.groups()) {
            if (g.commanded() || g.steady() == 0) {
                continue;
            }
            switch (g.name()) {
                case BOWS -> bows(g, own, enemy, fx, fz, gap);
                case HORSE -> horse(g, them, own, enemy, fx, fz, d, gap);
                case LEADERS -> leaders(g, fx, fz, gap);
                default -> foot(g, them, own, enemy, fx, fz, d, gap, shields, theirs);
            }
        }
    }

    private void turn(Stage next) {
        stage = next;
        since = 0;
    }

    private void foot(Group g, Force them, double[] own, double[] enemy, double fx, double fz, double d, double gap, boolean shields, int theirs) {
        if (stage == Stage.CLASH) {
            // Beaten back and alone: together again before the next try.
            if (g.order() == Order.CHARGE && gap > 26 && regroup++ > 8) {
                regroup = 0;
                turn(Stage.APPROACH);
                return;
            }
            if (since < 20 * (75 - 70 * boldness) && gap < 30 && force.steady() < 1.8 * them.steady()) {
                press(g, them, fx, fz);
            } else {
                g.charge();
            }
            return;
        }
        boolean wall = shields && theirs > 3;
        g.form(wall && gap < VOLLEYS ? Formation.WALL : Formation.LINE);
        double stop = stage == Stage.APPROACH ? SHOOTING - 3 : Math.max(20, d);
        double px = enemy[0] - fx * stop;
        double pz = enemy[1] - fz * stop;
        if (stage == Stage.SHOOT) {
            // Holds the ground it has.
            px = g.x;
            pz = g.z;
        }
        g.hold(px, pz, fx, fz);
    }

    private static final double VOLLEYS = 52;

    /** Walks the line up to theirs and keeps it there: only the front rank fights, and those behind step up when it thins. */
    private void press(Group g, Force them, double fx, double fz) {
        g.form(Formation.LINE);
        double ahead = 60;
        for (Soldier o : them.soldiers) {
            if (!o.steady() || o.arm() != Arm.FOOT) {
                continue;
            }
            double along = (o.x - g.x) * fx + (o.z - g.z) * fz;
            double beside = Math.abs((o.x - g.x) * fz - (o.z - g.z) * fx);
            if (along > -4 && beside < 2 + g.formation().width(g.steady(), 1) / 2) {
                ahead = Math.min(ahead, along);
            }
        }
        if (ahead > 40) {
            g.charge();
            return;
        }
        // Blade to blade, but not through each other: where the lines have mixed, both give a step.
        double step = Math.max(-1, ahead - 2.8);
        g.hold(g.x + fx * step, g.z + fz * step, fx, fz);
    }

    private void bows(Group g, double[] own, double[] enemy, double fx, double fz, double gap) {
        g.form(Formation.LOOSE);
        Group foot = force.group(FOOT);
        if (foot == null || foot.steady() == 0 || foot.commanded() && foot.order() == Order.FOLLOW) {
            // Alone. They keep their distance while there is any to keep.
            double[] here = foot(g);
            double back = (here[0] - force.edgeX()) * force.faceX() + (here[1] - force.edgeZ()) * force.faceZ();
            if (gap < 24 && back < Field.DEPTH - Field.START - 8) {
                g.hold(here[0], here[1], fx, fz);
            } else {
                g.hold(enemy[0] - fx * 34, enemy[1] - fz * 34, fx, fz);
            }
            return;
        }
        double ax = foot.order() == Order.HOLD ? foot.x : foot(foot)[0];
        double az = foot.order() == Order.HOLD ? foot.z : foot(foot)[1];
        // In front of the line while there is room, behind it once it gets close.
        double ahead = stage == Stage.CLASH || gap < 24 ? -7 : 5;
        if (stage == Stage.CLASH && g.order() == Order.HOLD) {
            // They stand where they are and shoot at whatever is not in the press.
            double off = Math.hypot(g.x - ax, g.z - az);
            if (off < 20) {
                return;
            }
        }
        g.hold(ax + fx * ahead, az + fz * ahead, fx, fz);
    }

    private double[] foot(Group g) {
        double x = 0;
        double z = 0;
        int n = 0;
        for (Soldier s : g.members) {
            if (s.steady()) {
                x += s.x;
                z += s.z;
                n++;
            }
        }
        return n == 0 ? new double[] {force.edgeX(), force.edgeZ()} : new double[] {x / n, z / n};
    }

    private void horse(Group g, Force them, double[] own, double[] enemy, double fx, double fz, double d, double gap) {
        boolean riders = false;
        double near = 99;
        for (Soldier o : them.soldiers) {
            if (o.up() && o.arm() == Arm.HORSE) {
                riders = true;
                for (Soldier s : g.members) {
                    if (s.steady()) {
                        near = Math.min(near, s.distance(o));
                    }
                }
            }
        }
        // Once the lines have met, or when the enemy's riders come for them.
        if (loosed || stage == Stage.CLASH && since > 60 || riders && near < 30 || count(force, Arm.FOOT) == 0 && gap < 42) {
            loosed = true;
            g.charge();
            return;
        }
        Group foot = force.group(FOOT);
        double half = foot == null ? 6 : foot.formation().width(foot.steady(), 1) / 2;
        double way = hand();
        double ax = foot == null || foot.steady() == 0 ? enemy[0] - fx * 40 : foot.x;
        double az = foot == null || foot.steady() == 0 ? enemy[1] - fz * 40 : foot.z;
        g.form(Formation.WEDGE);
        g.hold(ax - fz * way * (half + 11) - fx * 4, az + fx * way * (half + 11) - fz * 4, fx, fz);
    }

    private void leaders(Group g, double fx, double fz, double gap) {
        Group foot = force.group(FOOT);
        if (foot == null || foot.steady() == 0 || stage == Stage.CLASH && boldness > 0.62 || gap < 9) {
            g.charge();
            return;
        }
        double[] at = stage == Stage.CLASH ? foot(foot) : new double[] {foot.x, foot.z};
        g.hold(at[0] - fx * 9, at[1] - fz * 9, fx, fz);
    }

    @Override
    public String toString() {
        return stage + " for " + since + " ticks";
    }

    // ---- what can be seen

    private boolean shields() {
        int with = 0;
        int all = 0;
        for (Soldier s : force.soldiers) {
            if (s.steady() && s.arm() == Arm.FOOT) {
                all++;
                with += s.fighter().loadout().shield().isPresent() ? 1 : 0;
            }
        }
        return with * 2 >= all && all > 0;
    }

    private double nearest(Force them) {
        double best = 999;
        boolean riders = count(force, Arm.FOOT) + count(force, Arm.BOW) == 0;
        for (Soldier s : force.soldiers) {
            if (!s.steady() || s.arm() == Arm.HORSE && !riders) {
                continue;
            }
            for (Soldier o : them.soldiers) {
                if (o.steady()) {
                    best = Math.min(best, s.distance(o));
                }
            }
        }
        return best;
    }

    private static int count(Force f, Arm arm) {
        int n = 0;
        for (Soldier s : f.soldiers) {
            n += s.steady() && s.arm() == arm ? 1 : 0;
        }
        return n;
    }

    /** Middle of those who still fight, mostly those on foot; null if there is nobody. */
    private static double[] middle(Force f, boolean any) {
        double x = 0;
        double z = 0;
        double n = 0;
        for (Soldier s : f.soldiers) {
            if (any ? s.up() : s.steady()) {
                double w = s.arm() == Arm.HORSE ? 0.2 : 1;
                x += s.x * w;
                z += s.z * w;
                n += w;
            }
        }
        return n == 0 ? null : new double[] {x / n, z / n};
    }
}
