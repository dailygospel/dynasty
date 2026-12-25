package dev.dynasty.combat.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The walls of a besieged place, and everything that is brought up to get past them. The first side of the {@link Field}
 * storms, the second defends. All of it is laid out along the wall: {@code u} runs along its outer face from the middle of
 * the gate, {@code v} into the place, both in blocks.
 *
 * <p>There are two ways through a wall, a broken gate and a breach, and two over it, ladders and a tower. Whoever is on the
 * wall and whoever is on the ground cannot touch each other, but arrows find their way both ways.
 */
public final class Works {
    /** Ways past a wall. */
    public enum Kind {
        /** Shut until the ram has done its work. */
        GATE,
        /** Where trebuchets have brought the wall down. */
        BREACH,
        /** Up from outside; it can be pushed over. */
        LADDER,
        /** Up from outside; nobody pushes that over. */
        TOWER,
        /** From the court up to the walls and back. */
        STAIR
    }

    /**
     * What walls are like, in blocks.
     *
     * @param high from the ground to where people stand on them
     * @param thick from their outer face to the inner one
     * @param gateHalf half the width of the passage
     * @param gateDeep from the outer face of the wall to where the passage ends
     * @param towers half the width of the gatehouse
     * @param out how far the gatehouse stands out before the wall
     */
    public record Rampart(double high, double thick, double gateHalf, double gateDeep, double towers, double out) {
    }

    /** One way past the wall. */
    public static final class Passage {
        private final Kind kind;
        private final double u;
        private final double half;
        private final double front;
        private final double deep;
        private boolean open;
        private double push;
        private int down;
        private int last = -99;
        private int queue;

        Passage(Kind kind, double u, double half, double front, double deep, boolean open) {
            this.kind = kind;
            this.u = u;
            this.half = half;
            this.front = front;
            this.deep = deep;
            this.open = open;
        }

        /** @return what sort of way it is */
        public Kind kind() {
            return kind;
        }

        /** @return where along the wall */
        public double u() {
            return u;
        }

        /** @return whether anybody can use it */
        public boolean open() {
            return open;
        }

        boolean ground() {
            return kind == Kind.GATE || kind == Kind.BREACH;
        }

        /** @return how far a ladder has been pushed away from the wall, 0 to 1 */
        public double pushed() {
            return push;
        }
    }

    /** Something heavy, or long, that people bring to the wall. */
    public static final class Engine {
        private final Kind kind;
        private final Passage way;
        private final double u;
        private final double stop;
        private double v;
        private int crew;
        private int idle;
        private int raising;

        Engine(Kind kind, Passage way, double u, double v, double stop) {
            this.kind = kind;
            this.way = way;
            this.u = u;
            this.v = v;
            this.stop = stop;
        }

        /** @return the way it is to open: a ram opens a {@link Kind#GATE} */
        public Kind kind() {
            return kind;
        }

        /** @return the way it opens */
        public Passage way() {
            return way;
        }

        /** @return where along the wall */
        public double u() {
            return u;
        }

        /** @return how far its front is from the wall, negative */
        public double v() {
            return v;
        }

        /** @return people who push or carry it at the moment */
        public int crew() {
            return crew;
        }

        /** @return how far a ladder has been put up, 0 to 1 */
        public double raised() {
            return Math.clamp(raising / (double) RAISE, 0, 1);
        }

        int wanted() {
            return kind == Kind.GATE ? 8 : kind == Kind.TOWER ? 8 : 3;
        }

        boolean there() {
            return v >= stop - 0.01;
        }
    }

    /** What happens at the wall, for those who show it. Somebody headless need not care. */
    public interface Watcher {
        /** The ram struck. @param left what is left of the gate, 0 to 1 */
        default void rammed(double left) {
        }

        /** The gate is open. */
        default void broken() {
        }

        /** A ladder stands. @param ladder which */
        default void raised(Engine ladder) {
        }

        /** A ladder has been pushed over. @param ladder which @param on everybody who was on it */
        default void toppled(Engine ladder, List<Soldier> on) {
        }

        /** The tower has let down its bridge. @param tower which */
        default void docked(Engine tower) {
        }

        /** Somebody drops a stone. @param by who @param at on whom */
        default void stone(Soldier by, Soldier at) {
        }
    }

    private static final double RAM_STOPS = -0.6;
    private static final int RAISE = 50;
    private static final double RAM = 0.05;
    private static final double TOWER = 0.032;
    private static final double CARRY = 0.13;
    /** Ticks between two strokes of the ram, and what one with a full crew takes off the gate. */
    private static final int STROKE = 64;
    private static final double BLOW = 0.065;
    /** Ticks between two people on the same ladder, and on the same tower. */
    private static final int RUNGS = 42;
    private static final int STEPS = 13;
    /** Blocks per tick up a ladder. */
    private static final double CLIMB = 0.11;
    /** Ticks a defender needs to push a ladder over that nobody holds, and until it can be put up again. */
    private static final double PUSH = 1 / 150.0;
    private static final int DOWN = 260;
    private static final int STONES = 50;
    /** Ticks for which a host waits for its ladders before it goes through a breach without them. */
    private static final int PATIENCE = 500;
    /** What it does for the nerve of people that they stand on their own walls. */
    private static final double HOME = 1.5;
    /** Blocks along the wall at which somebody up there takes notice of an enemy. */
    private static final double WATCH = 15;
    /** Blocks from the wall at which those wait who have nothing to push. */
    private static final double WAITING = 30;

    private final Rampart wall;
    private final double x;
    private final double z;
    private final double fx;
    private final double fz;
    private final Watcher watcher;
    private final List<Passage> passages = new ArrayList<>();
    private final List<Engine> engines = new ArrayList<>();
    private final List<double[]> stretches;
    private final Passage gate;
    private double base;
    private double strength = 1;
    private int time;

    /**
     * @param wall what the walls are like
     * @param x middle of the gate on the outer face of the wall, blocks
     * @param z middle of the gate on the outer face of the wall, blocks
     * @param fx way into the place
     * @param fz way into the place
     * @param base height of the ground
     * @param stretches pieces of straight wall that can be reached from the gate, from and to along the wall
     * @param breach middle of the breach along the wall; NaN if there is none
     * @param ladders where ladders are to be put up
     * @param tower where a siege tower is to dock; NaN if there is none
     * @param shut whether there is still a gate to be broken
     * @param watcher whoever shows what happens
     */
    public Works(Rampart wall, double x, double z, double fx, double fz, double base, List<double[]> stretches, double breach, double[] ladders, double tower, boolean shut, Watcher watcher) {
        this.wall = wall;
        this.x = x;
        this.z = z;
        double n = Math.hypot(fx, fz);
        this.fx = fx / n;
        this.fz = fz / n;
        this.base = base;
        this.stretches = List.copyOf(stretches);
        this.watcher = watcher;
        gate = new Passage(Kind.GATE, 0, wall.gateHalf, -wall.out, wall.gateDeep, !shut);
        passages.add(gate);
        if (!shut) {
            strength = 0;
        }
        if (!Double.isNaN(breach)) {
            passages.add(new Passage(Kind.BREACH, breach, 3.2, 0, wall.thick, true));
        }
        if (shut) {
            engines.add(new Engine(Kind.GATE, gate, 0, -36, RAM_STOPS - wall.out));
        }
        for (double u : ladders) {
            Passage p = new Passage(Kind.LADDER, u, 0.5, 0, wall.thick, false);
            passages.add(p);
            engines.add(new Engine(Kind.LADDER, p, u, -Field.START - 2, -1.4));
        }
        if (!Double.isNaN(tower)) {
            Passage p = new Passage(Kind.TOWER, tower, 1.5, 0, wall.thick, false);
            passages.add(p);
            engines.add(new Engine(Kind.TOWER, p, tower, -34, -0.4));
        }
        for (double[] s : stretches) {
            // One close to the gate on each side: that is where they are needed.
            double in = Math.abs(s[0]) < Math.abs(s[1]) ? s[0] + 2.5 : s[1] - 2.5;
            passages.add(new Passage(Kind.STAIR, in, 0.5, 0, wall.thick, true));
        }
    }

    // ---- where things are

    /** @param px blocks east @param pz blocks south @return blocks along the wall */
    public double u(double px, double pz) {
        return -(px - x) * fz + (pz - z) * fx;
    }

    /** @param px blocks east @param pz blocks south @return blocks into the place; negative outside */
    public double v(double px, double pz) {
        return (px - x) * fx + (pz - z) * fz;
    }

    /** @param u along the wall @param v into the place @return blocks east */
    public double x(double u, double v) {
        return x - fz * u + fx * v;
    }

    /** @param u along the wall @param v into the place @return blocks south */
    public double z(double u, double v) {
        return z + fx * u + fz * v;
    }

    /** @return way into the place, east */
    public double faceX() {
        return fx;
    }

    /** @return way into the place, south */
    public double faceZ() {
        return fz;
    }

    /** @return what the walls are like */
    public Rampart wall() {
        return wall;
    }

    /** @return height of the ground before the gate */
    public double base() {
        return base;
    }

    /** @return all ways past the wall */
    public List<Passage> passages() {
        return Collections.unmodifiableList(passages);
    }

    /** @return everything that is brought up */
    public List<Engine> engines() {
        return Collections.unmodifiableList(engines);
    }

    /** @return what is left of the gate, 0 to 1 */
    public double gate() {
        return strength;
    }

    /** @return whether there is a way in on foot */
    public boolean opened() {
        for (Passage p : passages) {
            if (p.ground() && p.open) {
                return true;
            }
        }
        return false;
    }

    private boolean inside(Soldier s) {
        return v(s.x, s.z) > wall.thick / 2;
    }

    /** Which stretch of the walls somebody up there stands on. */
    private int stretch(Soldier s) {
        return u(s.x, s.z) < 0 ? 0 : 1;
    }

    /** The world has moved somebody: they may have fallen off the wall, or come up it by themselves. */
    void settle(Soldier s) {
        if (s.on == null) {
            double v = v(s.x, s.z);
            s.deck = s.y - base > wall.high * 0.7 && v > -1.5 && v < Math.max(wall.thick, wall.gateDeep) + 1.5;
        }
    }

    /** Whether one could strike the other, or at least walk up to them. */
    boolean reaches(Soldier s, Soldier o, boolean bow) {
        if (s.on != null || o.on != null && !bow) {
            return false;
        }
        double d = s.distance(o);
        if (s.deck || o.deck) {
            if (bow) {
                return !s.deck || !o.deck || stretch(s) == stretch(o);
            }
            return s.deck && o.deck && stretch(s) == stretch(o) && (d < WATCH || s.side() == 0);
        }
        boolean across = inside(s) != inside(o);
        return !across || !bow && opened() && (d < 9 || s.side() == 0) || d < 3;
    }

    /**
     * The way on foot to somewhere on the ground: straight, or first through a hole in the wall.
     *
     * @return blocks east and south of where to turn now
     */
    double[] way(Soldier s, double tx, double tz) {
        double su = u(s.x, s.z);
        double sv = v(s.x, s.z);
        double tu = u(tx, tz);
        double tv = v(tx, tz);
        boolean out = sv < 0;
        Passage in = within(su, sv);
        if (in == null && (sv < wall.thick / 2) == (tv < wall.thick / 2)) {
            return new double[] {tx, tz};
        }
        Passage best = in;
        double least = Double.MAX_VALUE;
        for (Passage p : passages) {
            if (in == null && p.ground() && p.open) {
                double cost = Math.abs(p.u - su) + Math.abs(p.u - tu) * 0.5 + p.queue * 0.8;
                if (cost < least) {
                    least = cost;
                    best = p;
                }
            }
        }
        if (best == null) {
            return new double[] {tx, tz};
        }
        // Not everybody down the middle.
        double lane = best.u + Math.clamp(su - best.u, -best.half + 0.7, best.half - 0.7);
        boolean goesIn = tv > wall.thick / 2;
        if (in != null || Math.abs(su - lane) < 0.6 && sv > best.front - 3 && sv < best.deep + 3) {
            double end = goesIn ? best.deep + 2 : best.front - 2;
            return new double[] {x(lane, end), z(lane, end)};
        }
        double mouth = out ? best.front - 1.8 : best.deep + 1.8;
        return new double[] {x(lane, mouth), z(lane, mouth)};
    }

    private Passage within(double u, double v) {
        for (Passage p : passages) {
            if (p.ground() && p.open && Math.abs(u - p.u) <= p.half + 0.3 && v > p.front - 0.3 && v < p.deep + 0.3) {
                return p;
            }
        }
        return null;
    }

    /**
     * Keeps somebody from walking through stone, where there is no stone to do that.
     *
     * @param s who
     * @param from where they stood, blocks east and south
     * @param to where they are about to stand
     * @return where they stand
     */
    double[] confine(Soldier s, double[] from, double[] to) {
        double u = u(to[0], to[1]);
        double v = v(to[0], to[1]);
        if (s.deck) {
            double[] on = stretches.get(Math.min(stretches.size() - 1, u(from[0], from[1]) < 0 ? 0 : 1));
            u = Math.clamp(u, Math.min(on[0], on[1]), Math.max(on[0], on[1]));
            v = Math.clamp(v, 1.4, wall.thick - 1.4);
            return new double[] {x(u, v), z(u, v)};
        }
        double front = Math.abs(u) < wall.towers ? -wall.out : 0;
        double deep = Math.abs(u) < wall.towers ? wall.gateDeep : wall.thick;
        if (v <= front || v >= deep || within(u, v) != null) {
            return to;
        }
        Passage p = within(u(from[0], from[1]), v(from[0], from[1]));
        if (p != null) {
            u = Math.clamp(u, p.u - p.half, p.u + p.half);
        } else {
            v = v(from[0], from[1]) <= (front + deep) / 2 ? front : deep;
        }
        return new double[] {x(u, v), z(u, v)};
    }

    // ---- before it begins

    /** Everybody inside goes to their post: archers and a third of the foot to the walls, the rest behind the gate. */
    void man(Force f) {
        for (Soldier s : f.soldiers) {
            if (s.post == null && !s.played()) {
                post(f, s);
                if (s.wall && s.post != null) {
                    s.deck = true;
                }
            }
        }
        f.hearten(HOME);
        Group foot = f.group(Captain.FOOT);
        double at = wall.gateDeep + 8;
        for (Group g : f.groups()) {
            if (!g.commanded()) {
                g.deploy(x(0, g == foot ? at : at + 7), z(0, g == foot ? at : at + 7), -fx, -fz);
            }
        }
    }

    /** Finds the emptiest place on the walls for somebody, or leaves them to the gate. */
    private void post(Force f, Soldier s) {
        boolean bow = s.trained() == Arm.BOW;
        int up = 0;
        int foot = 0;
        for (Soldier o : f.soldiers) {
            if (o != s && o.steady() && o.trained() != Arm.BOW) {
                foot++;
                up += o.wall ? 1 : 0;
            }
        }
        if (s.group() == null || s.group().name().equals(Captain.LEADERS) || s.group().commanded() || !bow && up * 5 >= foot * 2 || stretches.isEmpty()) {
            return;
        }
        double best = -1;
        double at = 0;
        for (double[] p : stretches) {
            double lo = Math.min(p[0], p[1]) + 1;
            double hi = Math.max(p[0], p[1]) - 1;
            for (double u = lo; u <= hi; u += 1.3) {
                double room = 6;
                for (Soldier o : f.soldiers) {
                    if (o != s && o.up() && o.wall && o.post != null) {
                        room = Math.min(room, Math.abs(u(o.post[0], o.post[1]) - u) + (bow == (o.trained() == Arm.BOW) ? 0 : 0.5));
                    }
                }
                // Close to the gate, and those with blades where ladders will come.
                room -= Math.abs(u) * 0.02;
                if (!bow) {
                    for (Engine e : engines) {
                        if (e.kind != Kind.GATE && Math.abs(e.u - u) < 3) {
                            room += 0.7;
                        }
                    }
                }
                if (room > best) {
                    best = room;
                    at = u;
                }
            }
        }
        double v = bow ? 2.1 : Math.min(3.2, wall.thick - 1.5);
        s.post = new double[] {x(at, v), z(at, v)};
        s.wall = true;
        if (bow) {
            // Whoever defends a wall has whole barrels of them.
            s.arrows = 90;
        }
    }

    // ---- every tick

    void tick(Field field, RandomGenerator random) {
        time++;
        Force them = field.force(0);
        Force us = field.force(1);
        if (time % 20 == 0) {
            for (Soldier s : us.soldiers) {
                if (s.steady() && !s.played() && s.post == null) {
                    post(us, s);
                }
            }
            command(them, us);
            hire(them);
        }
        for (Passage p : passages) {
            p.queue = 0;
        }
        for (Soldier s : them.soldiers) {
            if (s.steady() && s.via != null) {
                s.via.queue++;
            }
        }
        for (Engine e : engines) {
            crew(e, them);
            advance(e, them, us, random);
        }
        if (time % STONES == 0 && strength > 0) {
            stones(them, us, random);
        }
        for (Force f : new Force[] {them, us}) {
            for (Soldier s : f.soldiers) {
                if (s.up() && s.on != null) {
                    climb(s);
                }
            }
        }
    }

    private void crew(Engine e, Force them) {
        e.crew = 0;
        for (Soldier s : them.soldiers) {
            if (!s.steady() || s.deck || s.on != null) {
                continue;
            }
            double du = u(s.x, s.z) - e.u;
            double dv = v(s.x, s.z) - e.v;
            // Anybody at hand counts, those who play included.
            if ((s.duty == e || s.played()) && Math.abs(du) < 3.4 && dv > (e.kind == Kind.LADDER ? -4 : -9) && dv < 2) {
                e.crew++;
            }
        }
    }

    private void advance(Engine e, Force them, Force us, RandomGenerator random) {
        if (!e.there()) {
            double share = Math.min(1, e.crew / (e.kind == Kind.LADDER ? 2.0 : 5.0));
            e.v = Math.min(e.stop, e.v + share * (e.kind == Kind.GATE ? RAM : e.kind == Kind.TOWER ? TOWER : CARRY));
            return;
        }
        switch (e.kind) {
            case GATE -> {
                if (strength > 0 && e.crew >= 2 && ++e.idle % STROKE == 0) {
                    strength = Math.max(0, strength - BLOW * Math.min(1, e.crew / 6.0));
                    watcher.rammed(strength);
                    if (strength <= 0) {
                        gate.open = true;
                        release(e, them);
                        watcher.broken();
                    }
                }
            }
            case TOWER -> {
                if (!e.way.open && ++e.idle > 40) {
                    e.way.open = true;
                    release(e, them);
                    watcher.docked(e);
                }
            }
            case LADDER -> ladder(e, them, us, random);
            default -> { }
        }
    }

    private void ladder(Engine e, Force them, Force us, RandomGenerator random) {
        Passage p = e.way;
        if (p.open) {
            // Somebody up there leans on it, as long as nobody is about to come over the top.
            int hands = 0;
            for (Soldier s : us.soldiers) {
                if (s.steady() && s.deck && s.foe == null && s.on == null && s.trained() != Arm.BOW && Math.abs(u(s.x, s.z) - p.u) < 2.6) {
                    hands++;
                }
            }
            boolean guarded = false;
            for (Soldier s : them.soldiers) {
                guarded |= s.up() && (s.on == p && s.climbed > 0.55 || s.deck && Math.abs(u(s.x, s.z) - p.u) < 3);
            }
            p.push = hands > 0 && !guarded ? p.push + PUSH * Math.min(2, hands) * (0.6 + 0.8 * random.nextDouble()) : Math.max(0, p.push - 0.01);
            if (p.push >= 1) {
                List<Soldier> on = new ArrayList<>();
                for (Soldier s : them.soldiers) {
                    if (s.up() && s.on == p) {
                        on.add(s);
                        s.on = null;
                        s.hoist = null;
                        s.climbed = 0;
                    }
                }
                p.open = false;
                p.push = 0;
                p.down = DOWN;
                e.raising = 0;
                watcher.toppled(e, on);
            }
            return;
        }
        if (p.down > 0) {
            p.down--;
        } else if (e.crew > 0 && ++e.raising >= RAISE) {
            p.open = true;
            release(e, them);
            watcher.raised(e);
        }
    }

    private static void release(Engine e, Force them) {
        for (Soldier s : them.soldiers) {
            if (s.duty == e) {
                s.duty = null;
            }
        }
    }

    /** Fills the crews: a ram that nobody pushes is firewood. */
    private void hire(Force them) {
        for (Engine e : engines) {
            if (e.way.open || e.kind == Kind.LADDER && e.way.down > DOWN / 2) {
                continue;
            }
            List<Soldier> crew = new ArrayList<>();
            List<Soldier> free = new ArrayList<>();
            for (Soldier s : them.soldiers) {
                if (s.duty == e && !s.steady()) {
                    s.duty = null;
                }
                if (s.duty == e) {
                    crew.add(s);
                } else if (s.steady() && !s.played() && s.duty == null && s.trained() != Arm.BOW && s.on == null && !s.deck && !inside(s) && s.group() != null && !s.group().commanded()
                        && !s.group().name().equals(Captain.LEADERS)) {
                    free.add(s);
                }
            }
            free.sort(Comparator.comparingDouble((Soldier s) -> s.distance(x(e.u, e.v), z(e.u, e.v))).thenComparingInt(Soldier::id));
            for (int i = 0; i < free.size() && crew.size() < e.wanted(); i++) {
                free.get(i).duty = e;
                crew.add(free.get(i));
            }
            for (int i = 0; i < crew.size(); i++) {
                crew.get(i).seat = i;
            }
        }
    }

    private void stones(Force them, Force us, RandomGenerator random) {
        List<Soldier> up = new ArrayList<>();
        for (Soldier s : us.soldiers) {
            if (s.steady() && s.deck && s.foe == null | s.trained() == Arm.BOW && Math.abs(u(s.x, s.z)) < wall.towers + 9) {
                up.add(s);
            }
        }
        List<Soldier> below = new ArrayList<>();
        for (Soldier s : them.soldiers) {
            if (s.up() && s.on == null && !s.deck && Math.abs(u(s.x, s.z)) < 3.5 && v(s.x, s.z) > -wall.out - 8 && v(s.x, s.z) < 1) {
                below.add(s);
            }
        }
        if (!up.isEmpty() && !below.isEmpty()) {
            watcher.stone(up.get(random.nextInt(up.size())), below.get(random.nextInt(below.size())));
        }
    }

    /** What each side as a whole is up to. */
    private void command(Force them, Force us) {
        // A hole in the wall alone is a trap: they go when the first ladders stand, too.
        boolean way = passages.stream().anyMatch(p -> p.open && p.kind != Kind.STAIR && p.kind != Kind.BREACH) || time > PATIENCE && opened();
        for (Group g : them.groups()) {
            if (g.commanded() || g.steady() == 0) {
                continue;
            }
            switch (g.name()) {
                case Captain.BOWS -> {
                    g.form(Formation.LOOSE);
                    g.hold(x(0, -WAITING), z(0, -WAITING), fx, fz);
                }
                case Captain.LEADERS -> {
                    if (gate.open && them.steady() > us.steady()) {
                        g.charge();
                    } else {
                        g.hold(x(0, -WAITING - 8), z(0, -WAITING - 8), fx, fz);
                    }
                }
                default -> {
                    if (way) {
                        g.charge();
                    } else {
                        g.form(Formation.WALL);
                        g.hold(x(0, -WAITING + 6), z(0, -WAITING + 6), fx, fz);
                    }
                }
            }
        }
        int through = 0;
        for (Soldier s : them.soldiers) {
            through += s.steady() && !s.deck && s.on == null && inside(s) ? 1 : 0;
        }
        for (Group g : us.groups()) {
            if (g.commanded() || g.steady() == 0) {
                continue;
            }
            if (g.name().equals(Captain.LEADERS) ? through > 6 : g.name().equals(Captain.FOOT) && (through > 3 || them.routed)) {
                g.charge();
            } else if (g.order() == Order.CHARGE && through == 0) {
                g.hold(x(0, wall.gateDeep + 8), z(0, wall.gateDeep + 8), -fx, -fz);
            }
        }
    }

    // ---- what one of them does

    /**
     * Whatever has to do with the wall comes first.
     *
     * @return where to move; null if the wall has nothing to do with it
     */
    Motion direct(Field field, Soldier s) {
        if (s.on != null) {
            s.brain.rest();
            s.fighter().guard(false, false);
            boolean up = s.on.kind == Kind.STAIR != s.rising;
            return Motion.still(Field.yaw(up ? fx : -fx, up ? fz : -fz));
        }
        if (s.broken) {
            return flee(field, s);
        }
        if (s.side() == 1) {
            if (s.wall && !s.deck && s.foe == null && inside(s)) {
                return mount(field, s, nearest(s, Kind.STAIR), true);
            }
            return null;
        }
        if (s.foe != null && s.distance(s.foe) < 7) {
            return null;
        }
        if (s.duty != null) {
            return serve(field, s);
        }
        if (s.group().order() != Order.CHARGE || s.trained() == Arm.BOW) {
            return null;
        }
        if (s.deck) {
            // The wall first, then down into the court.
            if (s.foe != null) {
                return null;
            }
            for (Soldier o : field.force(1).soldiers) {
                if (o.steady() && o.deck && stretch(o) == stretch(s)) {
                    return null;
                }
            }
            return mount(field, s, nearest(s, Kind.STAIR), false);
        }
        if (inside(s)) {
            // Nobody left in the court: up to those who still hold the walls.
            boolean below = false;
            boolean above = false;
            for (Soldier o : field.force(1).soldiers) {
                below |= o.steady() && !o.deck && o.on == null;
                above |= o.steady() && o.deck;
            }
            return s.foe == null && above && (!below || s.id() % 4 == 0) ? mount(field, s, nearest(s, Kind.STAIR), true) : null;
        }
        if (s.foe != null) {
            return null;
        }
        Passage p = choose(s);
        s.via = p;
        if (p == null) {
            return field.wait(s);
        }
        if (p.ground()) {
            double[] w = way(s, x(p.u, p.deep + 6), z(p.u, p.deep + 6));
            return field.walk(s, w[0], w[1], 1.25);
        }
        return mount(field, s, p, true);
    }

    /** The way in with the shortest queue. */
    private Passage choose(Soldier s) {
        Passage best = null;
        double least = 60;
        for (Passage p : passages) {
            if (!p.open || p.kind == Kind.STAIR) {
                continue;
            }
            int queue = p.queue - (s.via == p ? 1 : 0);
            if (p.kind == Kind.LADDER && queue > 6 || p.kind == Kind.TOWER && queue > 12) {
                continue;
            }
            double cost = Math.abs(u(s.x, s.z) - p.u) + queue * (p.kind == Kind.LADDER ? 4 : p.kind == Kind.TOWER ? 1.5 : 0.6) - (p == s.via ? 5 : 0);
            if (cost < least) {
                least = cost;
                best = p;
            }
        }
        return best;
    }

    private Passage nearest(Soldier s, Kind kind) {
        double u = u(s.x, s.z);
        return passages.stream().filter(p -> p.kind == kind && p.open && (!s.deck || p.u < 0 == u < 0)).min(Comparator.comparingDouble(p -> Math.abs(p.u - u))).orElse(null);
    }

    /** To the foot of a ladder and up, or to its head and down. */
    private Motion mount(Field field, Soldier s, Passage p, boolean up) {
        if (p == null) {
            return null;
        }
        boolean stair = p.kind == Kind.STAIR;
        double foot = stair ? p.deep + 0.9 : p.kind == Kind.TOWER ? -4.5 : -1.3;
        double v = up ? foot : stair ? p.deep - 1.6 : 1.8;
        double tx = x(p.u, v);
        double tz = z(p.u, v);
        double d = s.distance(tx, tz);
        int pause = stair ? 10 : p.kind == Kind.TOWER ? STEPS : RUNGS;
        if (d < (up ? 1.3 : 1.6) && time - p.last >= pause) {
            p.last = time;
            s.on = p;
            s.rising = up;
            s.climbed = up ? 0 : 1;
            s.brain.rest();
            climb(s);
            return Motion.still(Field.yaw(fx, fz));
        }
        if (d < 1.1) {
            return field.stay(s, Field.yaw(up && stair ? -fx : fx, up && stair ? -fz : fz));
        }
        return field.walk(s, tx, tz, d > 6 ? 1.3 : 1);
    }

    /** One step on the way up or down. */
    private void climb(Soldier s) {
        Passage p = s.on;
        double step = CLIMB * (p.kind == Kind.LADDER ? 1 : 1.35) / (wall.high + 2);
        s.climbed += s.rising ? step : -step;
        boolean stair = p.kind == Kind.STAIR;
        double foot = stair ? p.deep + 0.9 : p.kind == Kind.TOWER ? -4.5 : -1.3;
        double head = stair ? p.deep - 1.6 : 1.9;
        double t = Math.clamp(s.climbed, 0, 1);
        // Up first, and over the top at the end.
        double rise = Math.min(1, t / 0.86);
        double over = Math.max(0, (t - 0.86) / 0.14);
        double lean = stair ? 0.4 : 0.8;
        double at = foot + (head - foot) * over + (stair ? -lean : lean) * rise * (1 - over);
        double y = base + (wall.high + 1.1) * rise - 1.1 * over;
        s.hoist = new double[] {x(p.u, at), y, z(p.u, at)};
        if (t >= 1 && s.rising || t <= 0 && !s.rising) {
            s.on = null;
            s.deck = s.rising;
            s.landed = true;
        }
    }

    private Motion serve(Field field, Soldier s) {
        Engine e = s.duty;
        double tu = e.u + (s.seat % 2 == 0 ? -1 : 1) * (e.kind == Kind.LADDER ? 0.55 : e.kind == Kind.TOWER ? 1.9 : 1.45);
        double tv = e.v - 1.2 - s.seat / 2 * 1.25;
        if (e.kind == Kind.LADDER && e.there()) {
            tv = -1.6 - s.seat * 0.5;
        }
        double tx = x(tu, tv);
        double tz = z(tu, tv);
        double d = s.distance(tx, tz);
        boolean shield = s.fighter().loadout().shield().isPresent();
        s.brain.rest();
        s.fighter().guard(shield && e.there() && e.kind != Kind.LADDER, false);
        return d < 0.3 ? field.stay(s, Field.yaw(fx, fz)) : field.walk(s, tx, tz, d > 4 ? 1.35 : 1);
    }

    /** Away from here, by whatever way there is; whoever has none turns round and fights. */
    private Motion flee(Field field, Soldier s) {
        if (s.deck) {
            Passage p = nearest(s, s.side() == 1 ? Kind.STAIR : Kind.LADDER);
            if (p == null && s.side() == 0) {
                p = nearest(s, Kind.TOWER);
            }
            if (p == null) {
                rally(s);
                return null;
            }
            return mount(field, s, p, false);
        }
        if (inside(s) != (s.side() == 1)) {
            if (!opened()) {
                rally(s);
                return null;
            }
            double[] w = way(s, field.force(s.side()).edgeX(), field.force(s.side()).edgeZ());
            return field.walk(s, w[0], w[1], 1.3);
        }
        return null;
    }

    private static void rally(Soldier s) {
        s.broken = false;
        s.nerve = 14;
    }

    /** @return people of the first side on the walls or behind them */
    public int over() {
        return over;
    }

    private int over;

    /** Counts who has got past the wall. @param f the first side */
    void count(Force f) {
        int n = 0;
        for (Soldier s : f.soldiers) {
            n += s.steady() && (s.deck || s.on == null && inside(s)) ? 1 : 0;
        }
        over = n;
    }
}
