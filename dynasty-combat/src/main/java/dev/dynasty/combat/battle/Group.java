package dev.dynasty.combat.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** People who take orders together and keep a formation. */
public final class Group {
    /** Those further than this from their place are waited for. */
    private static final double LAG = 5;

    private final int side;
    private final String name;
    private final Arm arm;
    final List<Soldier> members = new ArrayList<>();

    private Order order = Order.HOLD;
    private Formation formation;
    private boolean fire = true;
    private boolean commanded;
    private Soldier leader;

    /** Middle of the front rank as it moves, and where it is to end up. */
    double x;
    double z;
    double goalX;
    double goalZ;
    /** The way the front looks. */
    double faceX;
    double faceZ = 1;
    private int counted = -1;
    private int age;
    private double lag;

    /**
     * @param side 0 or 1
     * @param name what it is called, such as {@code foot}
     * @param arm what its people do; null for a company in which everybody does something else
     */
    public Group(int side, String name, Arm arm) {
        this.side = side;
        this.name = name;
        this.arm = arm;
        this.formation = usual();
    }

    private Formation usual() {
        return arm == Arm.HORSE ? Formation.WEDGE : arm == Arm.BOW ? Formation.LOOSE : Formation.LINE;
    }

    /** @param s somebody who joins */
    public void add(Soldier s) {
        s.group = this;
        members.add(s);
        counted = -1;
    }

    // ---- orders

    /**
     * Stay with somebody.
     *
     * @param who leads
     */
    public void follow(Soldier who) {
        leader = who;
        order = Order.FOLLOW;
    }

    /**
     * Go somewhere in formation and keep the place.
     *
     * @param px middle of the front rank
     * @param pz middle of the front rank
     * @param fx way to look
     * @param fz way to look
     */
    public void hold(double px, double pz, double fx, double fz) {
        double n = Math.max(1e-6, Math.hypot(fx, fz));
        goalX = px;
        goalZ = pz;
        if (order != Order.HOLD) {
            // The formation gathers where its people are and walks from there.
            gather();
        }
        order = Order.HOLD;
        faceX = fx / n;
        faceZ = fz / n;
    }

    /** At them, everybody. */
    public void charge() {
        order = Order.CHARGE;
    }

    /** Back to where they came from. */
    public void retreat() {
        order = Order.RETREAT;
    }

    /** @param next how to stand from now on */
    public void form(Formation next) {
        if (next != formation) {
            formation = next;
            counted = -1;
        }
    }

    /** @param at will whether archers shoot as they see fit; otherwise they keep their arrows */
    public void fire(boolean at) {
        fire = at;
    }

    /** @param by whether somebody who plays gives the orders; the captain of their side leaves them alone then */
    public void command(boolean by) {
        commanded = by;
    }

    /**
     * Places the formation at once, before anybody has moved.
     *
     * @param px middle of the front rank
     * @param pz middle of the front rank
     * @param fx way to look
     * @param fz way to look
     */
    public void deploy(double px, double pz, double fx, double fz) {
        order = Order.HOLD;
        hold(px, pz, fx, fz);
        x = px;
        z = pz;
        arrange();
    }

    // ---- places

    private void gather() {
        double sx = 0;
        double sz = 0;
        int n = 0;
        for (Soldier s : members) {
            if (s.steady()) {
                sx += s.x;
                sz += s.z;
                n++;
            }
        }
        if (n > 0) {
            x = sx / n;
            z = sz / n;
        }
        counted = -1;
    }

    /** Gives everybody a place: shields and veterans in front, bows behind, nobody across anybody else's path. */
    void arrange() {
        List<Soldier> here = new ArrayList<>();
        for (Soldier s : members) {
            if (s.steady()) {
                here.add(s);
            }
        }
        counted = here.size();
        double[][] places = formation.places(counted, scale());
        here.sort(Comparator.comparingDouble((Soldier s) -> rank(s)).thenComparingInt(Soldier::id));
        int from = 0;
        while (from < counted) {
            int to = from;
            while (to < counted && places[to][1] == places[from][1]) {
                to++;
            }
            List<Soldier> rank = here.subList(from, to);
            // Places run from the left hand to the right.
            rank.sort(Comparator.comparingDouble((Soldier s) -> right(s.x - x, s.z - z)).thenComparingInt(Soldier::id));
            for (int i = 0; i < rank.size(); i++) {
                rank.get(i).right = places[from + i][0];
                rank.get(i).back = places[from + i][1];
            }
            from = to;
        }
    }

    /** @return blocks from the first to the last of its front rank, for those who still stand */
    public double width() {
        return formation.width(Math.max(1, steady()), scale());
    }

    double scale() {
        return arm == Arm.HORSE && formation != Formation.WEDGE ? 1.7 : 1;
    }

    private double rank(Soldier s) {
        boolean shield = s.fighter().loadout().shield().isPresent();
        double depth = -(s.x - x) * faceX - (s.z - z) * faceZ;
        return (s.arm() == Arm.BOW ? 1000 : s.arm() == Arm.HORSE ? 500 : 0) + (shield ? 0 : 30) - 8 * s.tier() + Math.clamp(depth, -4, 4);
    }

    private double right(double dx, double dz) {
        return -dx * faceZ + dz * faceX;
    }

    /**
     * @param s one of its people
     * @return blocks east of their place in the formation
     */
    public double placeX(Soldier s) {
        return x - faceZ * s.right - faceX * s.back;
    }

    /**
     * @param s one of its people
     * @return blocks south of their place in the formation
     */
    public double placeZ(Soldier s) {
        return z + faceX * s.right - faceZ * s.back;
    }

    /** Moves the formation on. */
    void tick() {
        age++;
        int steady = 0;
        double worst = 0;
        double slowest = 0.24;
        for (Soldier s : members) {
            if (s.steady()) {
                steady++;
                slowest = Math.min(slowest, s.steed != null ? 0.24 : s.pace());
            }
        }
        if (steady == 0) {
            return;
        }
        if (order == Order.FOLLOW && leader != null) {
            double yaw = Math.toRadians(leader.yaw);
            double fx = -Math.sin(yaw);
            double fz = Math.cos(yaw);
            // They turn with whoever leads, but not at every glance over the shoulder.
            faceX += (fx - faceX) * 0.04;
            faceZ += (fz - faceZ) * 0.04;
            double n = Math.max(1e-3, Math.hypot(faceX, faceZ));
            faceX /= n;
            faceZ /= n;
            goalX = leader.x - faceX * 2.6;
            goalZ = leader.z - faceZ * 2.6;
            x = goalX;
            z = goalZ;
        } else if (order == Order.HOLD) {
            if (age % 10 == 0) {
                int late = 0;
                for (Soldier s : members) {
                    if (s.steady() && s.distance(placeX(s), placeZ(s)) > LAG) {
                        late++;
                    }
                }
                lag = late / (double) steady;
            }
            double dx = goalX - x;
            double dz = goalZ - z;
            double d = Math.hypot(dx, dz);
            double step = slowest * 0.82 * formation.pace() * (lag > 0.5 ? 0 : lag > 0.25 ? 0.5 : 1);
            if (d > step) {
                x += dx / d * step;
                z += dz / d * step;
            } else {
                x = goalX;
                z = goalZ;
            }
        }
        if (steady != counted && (counted < 0 || age % 40 == 0)) {
            arrange();
        }
    }

    /** An arrow found one of them: those beside raise their shields. */
    void shotAt(Soldier who) {
        for (Soldier s : members) {
            if (s.distance(who) < 5) {
                s.cover = Soldier.COVER;
            }
        }
    }

    // ---- what anybody may ask

    /** @return 0 or 1 */
    public int side() {
        return side;
    }

    /** @return what it is called */
    public String name() {
        return name;
    }

    /** @return what its people do; null for a mixed company */
    public Arm arm() {
        return arm;
    }

    /** @return its people, the fallen included */
    public List<Soldier> members() {
        return Collections.unmodifiableList(members);
    }

    /** @return what it has been told */
    public Order order() {
        return order;
    }

    /** @return how it stands */
    public Formation formation() {
        return formation;
    }

    /** @return whether its archers shoot as they see fit */
    public boolean fire() {
        return fire;
    }

    /** @return whether somebody who plays gives the orders */
    public boolean commanded() {
        return commanded;
    }

    /** @return whom it follows; null if nobody */
    public Soldier leader() {
        return leader;
    }

    /** @return how many still fight */
    public int steady() {
        int n = 0;
        for (Soldier s : members) {
            n += s.steady() ? 1 : 0;
        }
        return n;
    }

    /** @return whether the formation has reached its place */
    public boolean arrived() {
        return order == Order.HOLD && Math.hypot(goalX - x, goalZ - z) < 0.5;
    }
}
