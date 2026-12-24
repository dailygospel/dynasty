package dev.dynasty.combat.battle;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Box;
import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.FightEvent;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Loadout;
import dev.dynasty.combat.Outcome;
import dev.dynasty.combat.Role;
import dev.dynasty.combat.Swing;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.mounted.Impact;
import dev.dynasty.combat.mounted.Steed;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import org.joml.Vector3d;

/**
 * A flat meadow on which whole battles are fought without Minecraft: the same soldiers, blades, arrows and horses, only
 * nobody watches. It is what the resolver for battles far from any player is measured against.
 */
public final class Meadow implements Field.World, Works.Watcher {
    /** Nobody fights longer than this: ten minutes. */
    public static final int LIMIT = 12000;
    private static final double WIDTH = 0.6;
    private static final double HEIGHT = 1.9;
    private static final double SADDLE = 0.82;

    private final CombatContent content;
    private final SplittableRandom random;
    private final Field field;
    private final List<List<Recruit>> waiting = List.of(new ArrayList<>(), new ArrayList<>());
    private final Map<Soldier, Body> bodies = new HashMap<>();
    private final List<Body> order = new ArrayList<>();
    private final Deque<Arrow> arrows = new ArrayDeque<>();
    private int ids;
    private int ticks;

    /** Flesh and blood of a soldier. */
    private static final class Body {
        final Soldier soldier;
        final Role role;
        final Loadout first;
        final double size;
        /** Height of the wall they may stand on. */
        double wall;
        double health;
        double horse;
        double x;
        double z;
        double vx;
        double vz;
        /** Ticks until feet that were swept away are on the ground again. */
        int air;
        double yaw;
        double pitch;
        double heading;
        double gait;
        /** Whom its horse rode down, and when. */
        final Map<Body, Integer> ridden = new HashMap<>();

        Body(Soldier soldier, Role role, Loadout first) {
            this.soldier = soldier;
            this.role = role;
            this.first = first;
            this.size = role.size();
            this.health = role.health();
            this.horse = role.steed().map(Steed::health).orElse(0.0);
        }

        double feet() {
            return soldier.hoist != null ? soldier.hoist[1] : soldier.deck ? wall : soldier.steed() != null ? SADDLE : 0;
        }

        Box box() {
            return Box.standing(x, feet(), z, WIDTH * size, HEIGHT * size);
        }

        Box mount() {
            return Box.standing(x, 0, z, 1.35, 1.6);
        }
    }

    private static final class Arrow {
        Body from;
        Blow blow;
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
    }

    /**
     * @param content weapons and people
     * @param one the first side, those who fight first in front
     * @param two the second side
     * @param skill how well each side is led, 0 to 20
     * @param boldness how soon each side attacks, 0 to 1
     * @param seed the battle goes the same way every time for the same number
     */
    public Meadow(CombatContent content, List<Recruit> one, List<Recruit> two, int[] skill, double[] boldness, long seed) {
        this(content, one, two, skill, boldness, seed, null);
    }

    /** What a wall on the meadow is like. */
    public record Walls(Works.Rampart rampart, int ladders, boolean tower, boolean breach) {
        /** Walls of a castle. @param host people who storm it @param breach whether there is a hole in them @return the walls */
        public static Walls castle(int host, boolean breach) {
            return new Walls(new Works.Rampart(12, 7, 2.5, 12, 11.5, 5), Math.clamp(host / 25, 2, 4), host >= 60, breach);
        }

        /** Walls of a town. @param host people who storm it @param breach whether there is a hole in them @return the walls */
        public static Walls town(int host, boolean breach) {
            return new Walls(new Works.Rampart(7, 5, 3.5, 8, 7.5, 3), Math.clamp(host / 25, 2, 4), host >= 60, breach);
        }

        private Works raise(Works.Watcher w) {
            double in = rampart.towers();
            double[] at = {-in - 4, in + 4, -in - 9, in + 9};
            return new Works(rampart, 0, 0, 0, 1, 0, List.of(new double[] {-in, -in - 26}, new double[] {in, in + 26}), breach ? in + 16 : Double.NaN,
                    java.util.Arrays.copyOf(at, ladders), tower ? -in - 15 : Double.NaN, true, w);
        }
    }

    /**
     * @param content weapons and people
     * @param one the first side, which storms if there is a wall
     * @param two the second side
     * @param skill how well each side is led, 0 to 20
     * @param boldness how soon each side attacks, 0 to 1
     * @param seed the battle goes the same way every time for the same number
     * @param walls what stands between them; null for nothing
     */
    public Meadow(CombatContent content, List<Recruit> one, List<Recruit> two, int[] skill, double[] boldness, long seed, Walls walls) {
        this.content = content;
        this.random = new SplittableRandom(seed);
        int[] room = Field.room(one.size(), two.size());
        waiting.get(0).addAll(one);
        waiting.get(1).addAll(two);
        this.field = new Field(this, 0, 0, 0, 1, new int[] {one.size(), two.size()}, skill, boldness, random.split());
        if (walls != null) {
            field.besiege(walls.raise(this));
        }
        for (int side = 0; side < 2; side++) {
            Force f = field.force(side);
            List<Body> here = enlist(f, f.call(room[side]));
            field.deploy(side);
            for (Body b : here) {
                put(b, b.soldier.placeX(), b.soldier.placeZ());
            }
        }
        field.begin();
    }

    private List<Body> enlist(Force f, int count) {
        List<Body> here = new ArrayList<>();
        // From everywhere in the list, so that every wave is a small army.
        List<Recruit> all = waiting.get(f.side());
        double step = all.size() / (double) Math.max(1, count);
        List<Recruit> chosen = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            chosen.add(all.get((int) (i * step)));
        }
        for (Recruit r : chosen) {
            all.remove(r);
            Role role = content.roles().get(r.role());
            Loadout kit = content.loadout(role);
            boolean rides = role.steed().isPresent() && field.works() == null;
            Soldier s = new Soldier(ids++, f.side(), role, new Fighter(content.rules(), kit), r.tier(), random.split());
            if (!rides) {
                s.mount(null);
            }
            Body b = new Body(s, role, kit);
            b.wall = field.works() == null ? 0 : field.works().wall().high();
            bodies.put(s, b);
            order.add(b);
            here.add(b);
            String name = switch (s.arm()) {
                case FOOT -> Captain.FOOT;
                case BOW -> Captain.BOWS;
                case HORSE -> Captain.HORSE;
            };
            Group g = f.group(name);
            field.join(s, g != null ? g : new Group(f.side(), name, s.arm()), true);
        }
        return here;
    }

    private void put(Body b, double x, double z) {
        b.x = x;
        b.z = z;
        b.yaw = Field.yaw(field.force(b.soldier.side()).faceX(), field.force(b.soldier.side()).faceZ());
        b.heading = b.yaw;
        b.soldier.stand(x, b.feet(), z, b.yaw);
        b.soldier.ride(0, b.heading);
    }

    // ---- what the field asks for

    @Override
    public void wave(Force force, int count) {
        List<Body> here = enlist(force, count);
        for (int i = 0; i < here.size(); i++) {
            double[] at = field.arrival(force, i, here.size());
            put(here.get(i), at[0], at[1]);
        }
    }

    @Override
    public void draw(Soldier who, boolean side) {
        Body b = bodies.get(who);
        Weapon second = b.role.sidearm().orElse(null);
        if (second != null) {
            who.fighter().equip(side ? new Loadout(second, b.first.shield(), b.first.armour()) : b.first);
        }
    }

    @Override
    public void nerve(Soldier who, boolean broken) {
    }

    @Override
    public void routed(Force force) {
    }

    // ---- time

    /** Fights until one side has given up, or until night falls. @return the side that won; -1 if none did */
    public int fight() {
        while (ticks < LIMIT && field.winner() < 0) {
            tick();
        }
        return field.winner();
    }

    /** Lets a tick pass. */
    public void tick() {
        ticks++;
        for (Body b : order) {
            if (b.soldier.up()) {
                b.soldier.stand(b.x, b.feet(), b.z, b.yaw);
                b.soldier.ride(b.gait, b.heading);
            }
        }
        field.tick();
        for (int i = 0; i < order.size(); i++) {
            Body b = order.get(i);
            if (b.soldier.up()) {
                step(b);
            }
        }
        for (int i = 0; i < order.size(); i++) {
            Body b = order.get(i);
            if (b.soldier.up()) {
                if (b.soldier.fighter().isCutting()) {
                    cut(b);
                }
                if (b.soldier.steed() != null) {
                    clash(b);
                }
            }
        }
        arrows.removeIf(this::fly);
    }

    private void step(Body b) {
        Fighter f = b.soldier.fighter();
        Motion m = field.direct(b.soldier);
        boolean helpless = f.act() == Act.STAGGER || f.act() == Act.REEL;
        if (!helpless) {
            double limit = f.isCutting() ? 4 : 24;
            b.yaw += Math.clamp(Math.IEEEremainder(m.yaw() - b.yaw, 360), -limit, limit);
            b.pitch = m.pitch();
        }
        f.tick();
        if (b.soldier.steed() != null) {
            b.heading = m.heading();
            b.gait = Math.hypot(m.x(), m.z());
        }
        double a = Math.toRadians(b.yaw);
        for (FightEvent e : f.drainEvents()) {
            if (e instanceof FightEvent.Swung swung && b.soldier.steed() == null) {
                b.vx += -Math.sin(a) * swung.move().lunge() * 0.4;
                b.vz += Math.cos(a) * swung.move().lunge() * 0.4;
            } else if (e instanceof FightEvent.Loosed l) {
                loose(b, l);
            }
        }
        double[] held = b.soldier.hoist();
        if (held != null) {
            b.x = held[0];
            b.z = held[2];
            b.vx = 0;
            b.vz = 0;
            return;
        }
        double nx = b.x + m.x() + b.vx;
        double nz = b.z + m.z() + b.vz;
        if (field.works() != null) {
            double[] at = field.works().confine(b.soldier, new double[] {b.x, b.z}, new double[] {nx, nz});
            nx = at[0];
            nz = at[1];
        }
        b.x = nx;
        b.z = nz;
        double drag = b.air > 0 ? 0.91 : 0.55;
        b.air--;
        b.vx *= drag;
        b.vz *= drag;
        double home = field.force(b.soldier.side()).edgeZ();
        if (b.soldier.broken() && Math.abs(b.z - home) < 4) {
            // Whoever reaches the trees has left the battle.
            b.soldier.fall();
        }
    }

    // ---- wounds

    private static double angle(Body of, double x, double z) {
        return Math.abs(Math.IEEEremainder(Field.yaw(x - of.x, z - of.z) - of.yaw, 360));
    }

    private void cut(Body a) {
        Fighter f = a.soldier.fighter();
        double reach = f.loadout().weapon().reach() + 2.2;
        List<Swing.Blade> path = null;
        for (Body v : order) {
            if (!v.soldier.up() || v.soldier.side() == a.soldier.side() || Math.abs(v.x - a.x) > reach || Math.abs(v.z - a.z) > reach) {
                continue;
            }
            if (path == null) {
                path = new ArrayList<>();
                Swing.path(f, new Swing.Stand(a.x, a.feet(), a.z, a.yaw, a.pitch, a.size), path::add);
            }
            boolean horse = false;
            Vector3d hit = meets(path, v.box(), f);
            if (hit == null && v.soldier.steed() != null) {
                hit = meets(path, v.mount(), f);
                horse = true;
            }
            if (hit != null && f.claim(v)) {
                Blow blow = Field.tempered(f.blow(angle(v, a.x, a.z)), f.loadout().weapon());
                if (a.soldier.steed() != null) {
                    blow = Impact.carried(blow, a.gait);
                }
                strike(v, blow, a, horse);
                if (!f.isCutting()) {
                    return;
                }
            }
        }
    }

    private static Vector3d meets(List<Swing.Blade> path, Box box, Fighter f) {
        for (int i = 1; i < path.size(); i++) {
            Vector3d hit = Swing.contact(path.get(i - 1), path.get(i), box, f.loadout().weapon().girth());
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }



    private void strike(Body v, Blow blow, Body by, boolean horse) {
        if (horse) {
            v.horse -= Impact.HORSEFLESH * blow.damage().against(v.soldier.steed().armour());
            v.gait *= Impact.CHECKED;
            if (v.horse <= 0) {
                unhorse(v);
            }
            return;
        }
        Outcome o = v.soldier.fighter().receive(blow);
        v.health -= o.health();
        if (by != null && !blow.missile()) {
            if (o.result() == Outcome.Result.PERFECT_BLOCK) {
                by.soldier.fighter().deflected();
            } else if (o.result() == Outcome.Result.BLOCKED) {
                by.soldier.fighter().rebuffed();
            }
        }
        double power = switch (o.result()) {
            case HIT -> blow.heavy() ? 0.55 : o.staggered() ? 0.35 : 0.16;
            case BLOCKED -> blow.heavy() ? 0.4 : 0.14;
            case GUARD_BROKEN -> 0.5;
            default -> 0;
        };
        if (power > 0 && by != null && v.soldier.steed() == null) {
            double d = Math.max(0.01, Math.hypot(v.x - by.x, v.z - by.z));
            v.vx = v.vx / 2 + (v.x - by.x) / d * power;
            v.vz = v.vz / 2 + (v.z - by.z) / d * power;
            v.air = 4;
        }
        v.soldier.harm(Math.max(0, v.health / v.role.health()), blow.missile());
        if (v.health <= 0) {
            field.fallen(v.soldier, by == null ? null : by.soldier);
        }
    }

    private static void unhorse(Body b) {
        b.soldier.mount(null);
        b.gait = 0;
        b.health -= 18;
        b.soldier.harm(Math.max(0, b.health / b.role.health()), false);
        b.soldier.shake(12);
    }

    /** Horse against man: the lance first, then the chest of the horse. */
    private void clash(Body r) {
        if (r.gait < 0.14) {
            r.ridden.clear();
            return;
        }
        double a = Math.toRadians(r.heading);
        double hx = -Math.sin(a);
        double hz = Math.cos(a);
        boolean lance = r.soldier.fighter().loadout().weapon().couched();
        if (lance && Field.couched(r.soldier)) {
            Body v = bodies.get(r.soldier.foe());
            double d = Math.hypot(v.x - r.x, v.z - r.z);
            if (d < Impact.LANCE && Math.abs(Math.IEEEremainder(Field.yaw(v.x - r.x, v.z - r.z) - r.heading, 360)) < Impact.AIM) {
                double closing = r.gait - (v.x - v.soldier.x()) * hx - (v.z - v.soldier.z()) * hz;
                Blow blow = Impact.lance(r.soldier.fighter().loadout().weapon(), r.soldier.steed(), closing, angle(v, r.x, r.z));
                strike(v, blow, null, false);
                draw(r.soldier, true);
            }
        }
        for (Body v : order) {
            if (v == r || !v.soldier.up() || v.soldier.side() == r.soldier.side() || v.soldier.steed() != null || ticks - r.ridden.getOrDefault(v, -Impact.AGAIN) < Impact.AGAIN) {
                continue;
            }
            double dx = v.x - r.x;
            double dz = v.z - r.z;
            double along = dx * hx + dz * hz;
            if (along < 0 || along > 1.5 || Math.abs(dx * hz - dz * hx) > 0.85) {
                continue;
            }
            r.ridden.put(v, ticks);
            boolean braced = v.soldier.fighter().act() == Act.GUARD && v.soldier.group() != null && v.soldier.group().formation() == Formation.WALL
                    && angle(v, r.x, r.z) < 70;
            strike(v, Impact.trample(r.soldier.steed(), r.gait, angle(v, r.x, r.z)), null, false);
            v.soldier.shake(10 - 2 * v.soldier.tier());
            if (braced) {
                r.horse -= 26;
                if (r.horse <= 0) {
                    unhorse(r);
                    return;
                }
            }
            v.vx = hx * r.gait * 0.9 + (dx * hz - dz * hx > 0 ? hz : -hz) * 0.2;
            v.vz = hz * r.gait * 0.9 - (dx * hz - dz * hx > 0 ? hx : -hx) * 0.2;
            v.air = 4;
            r.gait *= Impact.kept(r.soldier.steed(), braced);
        }
    }

    // ---- arrows

    private void loose(Body b, FightEvent.Loosed l) {
        Arrow a = new Arrow();
        b.soldier.loosed();
        a.from = b;
        double force = 0.25 + 0.75 * l.power();
        a.blow = new Blow(b.soldier.fighter().loadout().weapon().damage().scaled(force), 14 * force, 32 * force, false, true, 0);
        double sd = l.spread() / 2;
        double yaw = Math.toRadians(b.yaw + random.nextGaussian() * sd);
        double pitch = Math.toRadians(b.pitch + random.nextGaussian() * sd);
        double v = 2.6 * (0.35 + 0.65 * l.power());
        a.x = b.x;
        a.y = b.feet() + 1.52 * b.size;
        a.z = b.z;
        a.vx = -Math.sin(yaw) * Math.cos(pitch) * v;
        a.vy = -Math.sin(pitch) * v;
        a.vz = Math.cos(yaw) * Math.cos(pitch) * v;
        arrows.add(a);
    }

    /** @return whether its flight is over */
    private boolean fly(Arrow a) {
        Vector3d from = new Vector3d(a.x, a.y, a.z);
        Vector3d to = new Vector3d(a.x + a.vx, a.y + a.vy, a.z + a.vz);
        Body first = null;
        boolean horse = false;
        double best = 2;
        for (Body v : order) {
            if (!v.soldier.up() || v.soldier.side() == a.from.soldier.side() || Math.abs(v.x - a.x) > 4 || Math.abs(v.z - a.z) > 4) {
                continue;
            }
            double t = v.box().entry(from, to, 0.3);
            if (t < best) {
                best = t;
                first = v;
                horse = false;
            }
            if (v.soldier.steed() != null) {
                t = v.mount().entry(from, to, 0.3);
                if (t < best) {
                    best = t;
                    first = v;
                    horse = true;
                }
            }
        }
        if (first != null) {
            Blow found = new Blow(a.blow.damage(), a.blow.poiseDamage(), a.blow.guardDamage(), false, true, angle(first, a.x - a.vx * 3, a.z - a.vz * 3));
            strike(first, Field.tempered(found, null), a.from, horse);
            return true;
        }
        a.x = to.x;
        a.y = to.y;
        a.z = to.z;
        a.vx *= 0.99;
        a.vy = a.vy * 0.99 - 0.05;
        a.vz *= 0.99;
        return a.y < 0 || field.works() != null && stopped(a);
    }

    /** An arrow meets the wall, or a merlon: whoever stands behind those is only half to be seen. */
    private boolean stopped(Arrow a) {
        Works w = field.works();
        double v = w.v(a.x, a.z);
        double before = w.v(a.x - a.vx, a.z - a.vz);
        double high = w.wall().high();
        boolean crosses = Math.min(v, before) < 0.8 && Math.max(v, before) >= 0.8;
        if (crosses && a.y < high + 2 && a.y > high) {
            return a.from.soldier.side() == 0 && random.nextDouble() < 0.55;
        }
        return v > 0 && v < w.wall().thick() && a.y < high;
    }

    // ---- at the wall

    @Override
    public void toppled(Works.Engine ladder, List<Soldier> on) {
        for (Soldier s : on) {
            Body b = bodies.get(s);
            hurt(b, 10 + random.nextDouble() * 26);
        }
    }

    @Override
    public void stone(Soldier by, Soldier at) {
        hurt(bodies.get(at), 22 + random.nextDouble() * 26);
    }

    private void hurt(Body b, double by) {
        b.health -= by;
        b.soldier.harm(Math.max(0, b.health / b.role.health()), false);
        if (b.health <= 0 && b.soldier.up()) {
            field.fallen(b.soldier, null);
        }
    }

    // ---- how it went

    /** @return the battle */
    public Field field() {
        return field;
    }

    /** @return ticks it took so far */
    public int ticks() {
        return ticks;
    }

    /**
     * @param side 0 or 1
     * @return people of that side who fell
     */
    public int fallen(int side) {
        int n = 0;
        for (Body b : order) {
            n += b.soldier.side() == side && b.health <= 0 ? 1 : 0;
        }
        return n;
    }
}
