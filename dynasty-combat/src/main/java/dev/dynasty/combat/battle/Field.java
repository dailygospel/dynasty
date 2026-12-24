package dev.dynasty.combat.battle;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Direction;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.brain.Senses;
import dev.dynasty.combat.brain.Steps;
import dev.dynasty.combat.mounted.Gallop;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * A battle. Once per tick the world reports where everybody is, calls {@link #tick}, asks {@link #direct} for every
 * soldier who is not played, and moves the bodies accordingly. Everything that decides a battle is in here and in the
 * fighters themselves, so a battle fought on a meadow without the game goes the way it would go in it.
 */
public final class Field {
    /** Blocks from the middle of the field to where each side comes from. */
    public static final double DEPTH = 74;
    /** Blocks from the middle of the field to where each side forms up. */
    public static final double START = 40;
    /** Blocks at which archers begin to shoot. */
    public static final double VOLLEY = 44;
    /** Most people that fight at the same time, both sides together. */
    public static final int CROWD = 150;
    /**
     * Share of the usual harm that soldiers do to each other. Between them a fight takes longer than a duel with a player,
     * so that there is time to see how a battle goes and to change it.
     */
    private static final double MERCY = 0.37;
    /** The same for long blades and axes: in a press there is no room to swing them. */
    private static final double MERCY_OF_LONG_BLADES = 0.235;
    /** The same for arrows that soldiers shoot at each other. */
    private static final double MERCY_OF_ARROWS = 0.5;
    /** Ticks between two waves of the same side. */
    static final int WAVE_PAUSE = 300;
    /** Fewer than this are not worth a horn. */
    private static final int WAVE = 6;

    /** Closer than this, two on foot fight; further apart they only approach. */
    private static final double ENGAGE = 6;
    private static final double SIGHT = 40;
    private static final double HOLLOW = 0.86;
    /** Blocks between two people of one side who stand shoulder to shoulder. */
    private static final double SHOULDERS = 0.7;
    private static final int PURSUIT = 160;
    /** Ticks after which a battle begins to wear everybody down. */
    private static final int WEARY = 3600;
    /** Ticks after which whoever has fewer people left leaves the field to the others. */
    private static final int LAST = 12000;
    /** How much longer a host stays for its spirits. */
    private static final double STAYING = 0.35;
    /** A host runs when fewer than this share of it are left, and fewer than that share of its enemies stand against them. */
    private static final double HALF = 0.45;
    private static final double OUTNUMBERED = 0.66;
    /** So few do not stay even against no more than themselves. */
    private static final double FEW = 0.22;

    /** What the field asks of whoever gives its people bodies. */
    public interface World {
        /**
         * Reserves come onto the field. Each has to be handed to {@link Field#join}.
         *
         * @param force side
         * @param count how many
         */
        void wave(Force force, int count);

        /**
         * Somebody changes weapons.
         *
         * @param who the soldier
         * @param side whether they draw their second weapon; false for the first
         */
        void draw(Soldier who, boolean side);

        /**
         * Somebody's nerve has gone, or has come back.
         *
         * @param who the soldier
         * @param broken whether they run
         */
        void nerve(Soldier who, boolean broken);

        /**
         * A whole side gives up.
         *
         * @param force side
         */
        void routed(Force force);
    }

    private final World world;
    private final RandomGenerator random;
    private final Force[] forces = new Force[2];
    private final double middleX;
    private final double middleZ;
    private int time;
    private int over = -1;
    private boolean begun;
    private Works works;

    /**
     * @param world whoever moves the bodies
     * @param x middle of the field
     * @param z middle of the field
     * @param dx way from the first side to the second
     * @param dz way from the first side to the second
     * @param reserves people of each side who wait behind the field
     * @param skill how well each side is led, 0 to 20
     * @param boldness how soon each side attacks, 0 to 1
     * @param random dice
     */
    public Field(World world, double x, double z, double dx, double dz, int[] reserves, int[] skill, double[] boldness, RandomGenerator random) {
        this.world = world;
        this.random = random;
        this.middleX = x;
        this.middleZ = z;
        double n = Math.hypot(dx, dz);
        double fx = dx / n;
        double fz = dz / n;
        forces[0] = new Force(0, x - fx * DEPTH, z - fz * DEPTH, fx, fz, skill[0], boldness[0], reserves[0], random);
        forces[1] = new Force(1, x + fx * DEPTH, z + fz * DEPTH, -fx, -fz, skill[1], boldness[1], reserves[1], random);
    }

    /**
     * Puts a wall between the two, with its gate in the middle of the field. The first side storms it.
     *
     * @param w wall, and what is brought up against it
     */
    public void besiege(Works w) {
        works = w;
    }

    /** @return the wall between the two; null in the open */
    public Works works() {
        return works;
    }

    /**
     * How many people of each side fit on the field, so that the bigger host may also look bigger.
     *
     * @param a people of the first side
     * @param b people of the second side
     * @return most of each at one time
     */
    public static int[] room(int a, int b) {
        if (a + b <= CROWD) {
            return new int[] {a, b};
        }
        double share = Math.clamp(a / (double) (a + b), 0.36, 0.64);
        int one = Math.min(a, (int) Math.round(CROWD * share));
        int two = Math.min(b, CROWD - one);
        return new int[] {Math.min(a, CROWD - two), two};
    }

    /**
     * Somebody takes the field.
     *
     * @param s soldier, already standing somewhere
     * @param group group they belong to
     * @param counted whether they were already counted as reserves; false for whoever comes on top of those
     */
    public void join(Soldier s, Group group, boolean counted) {
        Force f = forces[s.side()];
        f.join(s, group);
        s.cheer(f.spirit());
        if (!counted) {
            f.enlist(1);
        }
    }

    /**
     * Somebody who plays takes the field.
     *
     * @param s their soldier
     */
    public void enter(Soldier s) {
        if (!forces[s.side()].soldiers.contains(s)) {
            forces[s.side()].soldiers.add(s);
        }
    }

    /**
     * Forms a side up before the battle. Afterwards everybody's place is {@link Group#placeX} and {@link Group#placeZ}.
     *
     * @param side 0 or 1
     */
    public void deploy(int side) {
        Force f = forces[side];
        if (works != null && side == 1) {
            works.man(f);
            return;
        }
        double fx = f.faceX();
        double fz = f.faceZ();
        double x = middleX - fx * START;
        double z = middleZ - fz * START;
        Group foot = f.group(Captain.FOOT);
        double half = foot == null ? 5 : foot.formation().width(foot.steady(), foot.scale()) / 2;
        for (Group g : f.groups()) {
            switch (g.name()) {
                case Captain.FOOT -> g.deploy(x, z, fx, fz);
                case Captain.BOWS -> g.deploy(x + fx * 6, z + fz * 6, fx, fz);
                case Captain.HORSE -> {
                    double way = f.captain().hand();
                    double off = half + 5 + g.formation().width(g.steady(), g.scale()) / 2;
                    g.deploy(x - fz * way * off, z + fx * way * off, fx, fz);
                }
                case Captain.LEADERS -> g.deploy(x - fx * 9, z - fz * 9, fx, fz);
                default -> {
                    double off = half + 5 + g.formation().width(g.steady(), g.scale()) / 2;
                    g.deploy(x + fz * f.captain().hand() * off, z - fx * f.captain().hand() * off, fx, fz);
                }
            }
        }
    }

    /**
     * Where somebody of a new wave appears.
     *
     * @param f side
     * @param n position in the wave
     * @param of size of the wave
     * @return blocks east and south
     */
    public double[] arrival(Force f, int n, int of) {
        double[] p = Formation.LINE.places(of, 1.15)[n];
        if (works != null && f.side() == 1) {
            // They come out of the houses, not from the other end of the town.
            double in = works.wall().gateDeep() + 16 + p[1];
            return new double[] {works.x(p[0], in), works.z(p[0], in)};
        }
        return new double[] {f.edgeX() - f.faceZ() * p[0] - f.faceX() * p[1], f.edgeZ() + f.faceX() * p[0] - f.faceZ() * p[1]};
    }

    /**
     * What a blow comes to that one soldier deals another in the press of a battle.
     *
     * @param b the blow, as it would land in a duel
     * @param with what it was struck with
     * @return the blow as it lands
     */
    public static Blow tempered(Blow b, Weapon with) {
        double share = b.missile() ? MERCY_OF_ARROWS : with.type() == WeaponClass.TWO_HANDED ? MERCY_OF_LONG_BLADES : MERCY;
        return new Blow(b.damage().scaled(share), b.poiseDamage(), b.guardDamage(), b.heavy(), b.missile(), b.angle());
    }

    /** From now on everybody fights. Until then they only stand there. */
    public void begin() {
        begun = true;
        time = 0;
    }

    /** @return whether the fighting has begun */
    public boolean begun() {
        return begun;
    }

    /** @return ticks since it began */
    public int time() {
        return time;
    }

    /**
     * @param side 0 or 1
     * @return that side
     */
    public Force force(int side) {
        return forces[side];
    }

    /** @return the side that won; -1 while it is still being decided */
    public int winner() {
        return over >= 0 && time - over > PURSUIT ? forces[0].routed ? 1 : 0 : -1;
    }

    /** @return whether one side has given up, be it that some still run */
    public boolean decided() {
        return over >= 0;
    }

    /** @return middle of the field, east */
    public double middleX() {
        return middleX;
    }

    /** @return middle of the field, south */
    public double middleZ() {
        return middleZ;
    }

    static double yaw(double dx, double dz) {
        return Math.toDegrees(Math.atan2(-dx, dz));
    }

    // ---- every tick

    /** Lets a tick pass, before anybody is told what to do. */
    public void tick() {
        time++;
        for (Force f : forces) {
            for (Group g : f.groups()) {
                g.tick();
            }
        }
        if (!begun) {
            return;
        }
        if (works != null) {
            for (Force f : forces) {
                for (Soldier s : f.soldiers) {
                    if (s.up()) {
                        works.settle(s);
                    }
                }
            }
            works.tick(this, random);
            works.count(forces[0]);
        }
        if (time % 5 == 0) {
            turns();
        }
        for (Force f : forces) {
            Force them = forces[1 - f.side()];
            for (Soldier s : f.soldiers) {
                if (!s.up() || s.played()) {
                    continue;
                }
                int beat = time + s.seed;
                boolean lost = s.foe != null && !s.foe.up();
                if (lost || beat % (s.foe == null ? 6 : 14) == 0) {
                    look(s, them);
                }
                if (beat % 10 == 0) {
                    feel(s, f, them);
                }
            }
            if ((time + 7 * f.side()) % 20 == 0) {
                if (over < 0) {
                    if (works == null) {
                        f.captain().think(this, them);
                    }
                    reinforce(f);
                    judge(f, them);
                }
            }
        }
    }

    /** Whose turn it is to strike: two at a time, so that a crowd is dangerous but not a wall of blades. */
    private void turns() {
        for (Force f : forces) {
            for (Soldier s : f.soldiers) {
                s.suitors = 0;
                s.turn = true;
            }
        }
        for (Force f : forces) {
            for (Soldier s : f.soldiers) {
                if (s.foe == null || !s.steady() || s.fighter().loadout().weapon().type() == WeaponClass.BOW) {
                    continue;
                }
                double d = s.distance(s.foe);
                if (d > 9) {
                    continue;
                }
                s.foe.suitors++;
                int before = 0;
                for (Soldier o : f.soldiers) {
                    if (o != s && o.foe == s.foe && o.steady()) {
                        double e = o.distance(o.foe);
                        if (e < d || e == d && o.id() < s.id()) {
                            before++;
                        }
                    }
                }
                s.turn = before < 2;
            }
        }
    }

    /** Finds somebody to fight. */
    private void look(Soldier s, Force them) {
        s.foe = null;
        double best = Double.MAX_VALUE;
        boolean bow = s.fighter().loadout().weapon().type() == WeaponClass.BOW;
        double far = bow ? VOLLEY + 4 : SIGHT;
        for (Soldier o : them.soldiers) {
            if (!o.up()) {
                continue;
            }
            double d = s.distance(o);
            if (d > far || works != null && !works.reaches(s, o, bow)) {
                continue;
            }
            double score = d + (o.broken ? 9 : 0);
            if (s.steed != null) {
                // Riders look for those who cannot stand up to a horse.
                boolean wall = o.group != null && o.group.formation() == Formation.WALL && o.group.order() == Order.HOLD;
                score = 0.5 * d + (o.arm() == Arm.BOW ? -9 : 0) + (wall ? 12 : 0) + 4 * o.suitors + (d < 7 && s.angle(o.x, o.z) > 60 ? 9 : 0) + (o.broken ? -7 : 0);
            } else if (bow) {
                // A volley falls on a crowd, not on whoever stands nearest.
                score = d < 12 ? d - 30 : 0.5 * d + (o.id() * 31 + s.seed) % 23 + (o.broken ? 20 : 0);
            } else {
                score += 2.4 * Math.max(0, o.suitors - (o == s.foe ? 1 : 0)) + (s.angle(o.x, o.z) > 100 ? 1.5 : 0);
            }
            if (score < best) {
                best = score;
                s.foe = o;
            }
        }
        s.clear = s.foe == null || !bow || lane(s, s.foe);
    }

    /** Whether an arrow has room: over some distance it flies above the heads of comrades. */
    private boolean lane(Soldier s, Soldier foe) {
        double dx = foe.x - s.x;
        double dz = foe.z - s.z;
        double d = Math.hypot(dx, dz);
        if (d > 13) {
            return true;
        }
        for (Soldier o : forces[s.side()].soldiers) {
            if (o == s || !o.up()) {
                continue;
            }
            double along = ((o.x - s.x) * dx + (o.z - s.z) * dz) / d;
            if (along > 0.3 && along < d && Math.abs((o.x - s.x) * dz - (o.z - s.z) * dx) / d < 0.55) {
                return false;
            }
        }
        return true;
    }

    // ---- nerve

    private void feel(Soldier s, Force f, Force them) {
        int friends = 1;
        int foes = 0;
        double near = 99;
        for (Soldier o : f.soldiers) {
            if (o != s && o.steady() && s.distance(o) < 10) {
                friends++;
            }
        }
        for (Soldier o : them.soldiers) {
            if (o.steady()) {
                double d = s.distance(o);
                near = Math.min(near, d);
                if (d < 10) {
                    foes++;
                }
            }
        }
        double lost = 1 - f.standing() / (double) Math.max(1, f.came());
        double theirs = 1 - them.standing() / (double) Math.max(1, them.came());
        double drift = 0.4 - 0.55 * Math.max(0, foes / (double) friends - 1.4) - 2.2 * Math.max(0, lost - theirs - 0.12) - 1.3 * Math.max(0, lost - 0.5);
        if (near > 14) {
            drift += 0.5;
        }
        // Nobody fights forever, and those who have lost more tire sooner.
        drift -= Math.max(0, time - (works == null ? WEARY : 2 * WEARY)) / (double) WEARY * (0.4 + 1.6 * lost);
        drift = drift < 0 ? drift / f.spirit() : drift * f.spirit();
        if (over >= 0 && f.routed) {
            drift = -99;
        }
        s.nerve = Math.min(s.calm + 6, s.nerve + drift);
        if (!s.broken && s.nerve <= 0) {
            s.broken = true;
            s.brokenFor = 0;
            s.foe = null;
            s.brain.rest();
            world.nerve(s, true);
            // Fear is catching.
            for (Soldier o : f.soldiers) {
                if (o != s && o.steady() && s.distance(o) < 8) {
                    o.shake(5 - o.tier());
                }
            }
        } else if (s.broken) {
            s.brokenFor += 10;
            if (near > 20 && s.brokenFor > 120 && !f.routed && s.nerve < 24) {
                s.nerve += 3;
            }
            if (s.nerve >= 24 && !f.routed && lost < 0.6) {
                s.broken = false;
                world.nerve(s, false);
            }
        }
    }

    /**
     * Somebody fell. Friends lose heart, enemies take it.
     *
     * @param who the fallen
     * @param by who did it; may be null
     */
    public void fallen(Soldier who, Soldier by) {
        who.fall();
        boolean leads = who.played() || who.group() != null && who.group().name().equals(Captain.LEADERS);
        int around = 0;
        for (Soldier o : forces[who.side()].soldiers) {
            around += o.steady() && o.distance(who) < 7 ? 1 : 0;
        }
        // One of many is a loss; one of three is a warning.
        double blow = 46.0 / (around + 4);
        for (Soldier o : forces[who.side()].soldiers) {
            if (o.steady() && o.distance(who) < (leads ? 24 : 7)) {
                o.shake((leads ? 10 : 0) + blow * (1.25 - 0.25 * o.tier()));
            }
        }
        for (Soldier o : forces[1 - who.side()].soldiers) {
            if (o.steady() && o.distance(who) < 7) {
                o.nerve = Math.min(o.calm + 6, o.nerve + (o == by ? 6 : 2));
            }
        }
    }

    /** Whether a side has had enough. */
    private void judge(Force f, Force them) {
        int here = f.standing();
        int there = them.standing();
        f.alone = f.steady() == 0 ? f.alone + 1 : 0;
        if (hold(f, them) < 1 || f.alone > 12 || time > (works == null ? LAST : LAST / 2) && here <= there) {
            f.routed = true;
            over = time;
            for (Soldier s : f.soldiers) {
                if (s.up() && !s.played()) {
                    s.nerve = Math.min(s.nerve, -1);
                }
            }
            world.routed(f);
        }
    }

    /** What a side has compared to what it needs to stay: below 1 it runs. */
    private static double hold(Force f, Force them) {
        int here = f.standing();
        int there = them.standing();
        if (here == 0) {
            return 0;
        }
        // On a good day they stay where on a bad one they would have thought of home.
        double fear = Math.pow(f.spirit(), -STAYING);
        double much = Math.max(here / (HALF * fear * f.came()), here / (OUTNUMBERED * fear * there));
        return here <= there ? Math.min(much, here / (FEW * fear * f.came())) : much;
    }

    /**
     * How far a side is from running.
     *
     * @param side 0 or 1
     * @return 1 as long as it is as good as whole, 0 when it runs
     */
    public double courage(int side) {
        Force f = forces[side];
        double whole = Math.max(1.2, Math.pow(f.spirit(), STAYING) / HALF);
        return f.routed ? 0 : Math.clamp((hold(f, forces[1 - side]) - 1) / (whole - 1), 0, 1);
    }

    private void reinforce(Force f) {
        int[] room = room(forces[0].came(), forces[1].came());
        // Whoever runs away is still in the way.
        int free = room[f.side()] - f.present();
        if (f.reserve() > 0 && time - f.lastWave >= WAVE_PAUSE && (free >= Math.min(f.reserve(), Math.max(WAVE, room[f.side()] / 4)) || free > 0 && f.steady() < 5)) {
            f.lastWave = time;
            f.waves++;
            world.wave(f, f.call(free));
        }
    }

    // ---- what everybody does

    /**
     * Decides what a soldier does this tick: moves their hands through their {@link dev.dynasty.combat.Fighter} and says
     * where the feet go. Call it once per tick for everybody who is up and not played, before the fighter's own tick.
     *
     * @param s soldier
     * @return where to move
     */
    public Motion direct(Soldier s) {
        s.cover--;
        if (works != null && begun) {
            Motion m = works.direct(this, s);
            if (m != null) {
                return m;
            }
        }
        Group g = s.group;
        Order order = begun ? g.order() : g.order() == Order.FOLLOW ? Order.FOLLOW : Order.HOLD;
        if (s.broken || order == Order.RETREAT) {
            return leave(s, order);
        }
        if (s.steed != null) {
            return ride(s, order);
        }
        Soldier foe = begun ? s.foe : null;
        if (foe == null) {
            return order == Order.CHARGE ? hunt(s) : keep(s, null);
        }
        double d = s.distance(foe);
        boolean bow = s.fighter().loadout().weapon().type() == WeaponClass.BOW;
        if (s.trained() == Arm.BOW) {
            boolean close = s.arrows <= 0 || d < (bow ? 3.4 : 8);
            if (close == bow) {
                world.draw(s, close);
                bow = !close;
            }
        }
        if (bow) {
            return shoot(s, foe, d, order);
        }
        if (order != Order.CHARGE && !within(s, foe, d)) {
            return keep(s, foe);
        }
        return fight(s, foe, d, order);
    }

    /** Whether an enemy is near enough to leave one's place for. */
    private boolean within(Soldier s, Soldier foe, double d) {
        // On a wall one goes to where they come over it.
        double leash = s.deck ? 14 : works != null ? 5 : s.group.formation().leash();
        if (d < 2.4) {
            return true;
        }
        return Math.hypot(foe.x - s.placeX(), foe.z - s.placeZ()) < leash + 1.6 && s.distance(s.placeX(), s.placeZ()) < leash + 1;
    }

    /** To one's place in the formation, eyes to the front. */
    private Motion keep(Soldier s, Soldier foe) {
        s.brain.rest();
        Group g = s.group;
        double px = s.placeX();
        double pz = s.placeZ();
        double dx = px - s.x;
        double dz = pz - s.z;
        double d = Math.hypot(dx, dz);
        boolean wall = g.formation() == Formation.WALL;
        boolean up = s.fighter().loadout().shield().isPresent() && (s.cover > 0 || wall && begun && d < 2.5);
        s.fighter().guard(up, false);
        double front = foe != null && s.distance(foe) < 14 ? yaw(foe.x - s.x, foe.z - s.z) : yaw(g.faceX, g.faceZ);
        if (d < 0.25) {
            Motion m = press(s, 0, 0, front, 0.8);
            return m;
        }
        boolean late = d > 2.2;
        double v = Math.min(s.pace() * (late ? 1.35 : 1) * (up ? 0.55 : 1), d * 0.4);
        return press(s, dx / d * v, dz / d * v, d > 3 ? yaw(dx, dz) : front, 0.8);
    }

    /** Nobody in sight: towards where the enemy is. */
    private Motion hunt(Soldier s) {
        s.brain.rest();
        Soldier near = null;
        double best = Double.MAX_VALUE;
        for (Soldier o : forces[1 - s.side()].soldiers) {
            if (o.up() && (works == null || s.deck == o.deck && o.on == null && (!s.deck || works.reaches(s, o, false)))) {
                double d = s.distance(o) + (o.broken ? 40 : 0);
                if (d < best) {
                    best = d;
                    near = o;
                }
            }
        }
        if (near == null || over >= 0 && best > SIGHT) {
            return press(s, 0, 0, s.yaw, 0.8);
        }
        if (works != null && !s.deck) {
            double[] w = works.way(s, near.x, near.z);
            return walk(s, w[0], w[1], 1.15);
        }
        double dx = near.x - s.x;
        double dz = near.z - s.z;
        double d = Math.max(0.01, Math.hypot(dx, dz));
        double v = s.pace() * 1.15;
        return press(s, dx / d * v, dz / d * v, yaw(dx, dz), 1.15);
    }

    private Motion fight(Soldier s, Soldier foe, double d, Order order) {
        double dx = (foe.x - s.x) / Math.max(d, 0.01);
        double dz = (foe.z - s.z) / Math.max(d, 0.01);
        double to = yaw(dx, dz);
        if (d > ENGAGE) {
            s.brain.rest();
            if (works != null && !s.deck) {
                double[] w = works.way(s, foe.x, foe.z);
                return walk(s, w[0], w[1], 1.2);
            }
            // The last stretch at a run.
            double v = s.pace() * (d < 24 ? 1.35 : 1.15);
            return press(s, dx * v, dz * v, to, 1.15);
        }
        double gap = Math.max(0.1, d - (foe.steed != null ? 0.35 : 0));
        if (foe.steed != null && foe.gait > 0.12 && s.fighter().act() != Act.STRIKE && s.fighter().act() != Act.DODGE) {
            return meet(s, foe, d, dx, dz, to);
        }
        Steps w = s.brain.think(new Senses(gap, foe.fighter(), foe.angle(s.x, s.z), true, s.turn && !foe.broken || foe.broken));
        s.steps = w;
        boolean formed = order != Order.CHARGE && s.group.formation() != Formation.LOOSE;
        double left = formed ? w.left() * 0.15 : w.left();
        double forward = w.forward();
        if (formed && s.group.formation() == Formation.WALL && s.fighter().act() == Act.READY && !s.turn) {
            s.fighter().guard(true, false);
        }
        if (s.fighter().act() == Act.DODGE) {
            return dash(s, dx, dz, to);
        }
        double n = Math.max(1, Math.hypot(forward, left));
        double v = s.pace() * s.fighter().pace() * (w.run() || foe.broken ? 1.3 : 1) / n;
        return press(s, (dx * forward + dz * left) * v, (dz * forward - dx * left) * v, to, HOLLOW);
    }

    /** A horse does not stand still to be hit: the blow has to be on its way before it is there. */
    private Motion meet(Soldier s, Soldier foe, double d, double dx, double dz, double to) {
        var f = s.fighter();
        s.brain.rest();
        double closing = -((foe.vx - s.vx) * dx + (foe.vz - s.vz) * dz);
        double reach = 1.3 + f.loadout().weapon().reach();
        boolean coming = closing > 0.05;
        int ready = f.loadout().weapon().moves().light(Direction.NONE, 0).activeStart();
        if (d < reach + Math.max(0, closing) * (ready + 1) && !f.isExhausted()) {
            f.press(Direction.NONE);
            f.release();
        } else if (coming && f.loadout().shield().isPresent()) {
            f.guard(true, false);
        }
        // Out of the way of the hooves, if somebody has their wits about them.
        double left = coming && d < 5 && s.tier() > 1 ? ((s.seed & 2) == 0 ? 0.6 : -0.6) : 0;
        double forward = coming ? 0 : 1;
        double v = s.pace() * f.pace() * (coming ? 1 : 1.3);
        return press(s, (dx * forward + dz * left) * v, (dz * forward - dx * left) * v, to, HOLLOW);
    }

    private static Motion dash(Soldier s, double dx, double dz, double to) {
        if (s.fighter().actTick() >= 7) {
            return Motion.still(to);
        }
        Direction way = s.fighter().dodging();
        double v = dev.dynasty.combat.Fighter.DODGE_DISTANCE / 7;
        return new Motion((dx * way.forward() + dz * way.left()) * v, (dz * way.forward() - dx * way.left()) * v, to, 0, to, false);
    }

    private Motion shoot(Soldier s, Soldier foe, double d, Order order) {
        Group g = s.group;
        double off = s.distance(s.placeX(), s.placeZ());
        boolean walking = order != Order.CHARGE && off > (s.fighter().act() == Act.DRAW ? 4 : 1.6);
        if (!g.fire() || walking || d > VOLLEY) {
            return order == Order.CHARGE ? hunt(s) : keep(s, foe);
        }
        double dx = (foe.x - s.x) / Math.max(d, 0.01);
        double dz = (foe.z - s.z) / Math.max(d, 0.01);
        s.clear = d > 13 || (time + s.seed) % 5 != 0 ? s.clear : lane(s, foe);
        Steps w = s.brain.think(new Senses(d, foe.fighter(), 180, s.clear, true));
        double[] aim = aim(d, foe.vx, foe.vz, foe.x - s.x, foe.z - s.z, works == null ? 0 : foe.y - s.y);
        if (s.fighter().act() == Act.DODGE) {
            return dash(s, dx, dz, aim[0]);
        }
        // In formation only whoever is threatened gives ground.
        double forward = order == Order.CHARGE || w.forward() < 0 ? w.forward() : 0;
        double left = order == Order.CHARGE ? w.left() : 0;
        double v = s.pace() * s.fighter().pace();
        return press(s, (dx * forward + dz * left) * v, (dz * forward - dx * left) * v, aim[0], aim[1], 1.0);
    }

    /**
     * Aims a bow: ahead of whoever moves, and high enough for the arrow to come down on them.
     *
     * @param d blocks to the target, on the ground
     * @param vx its movement, blocks per tick
     * @param vz its movement, blocks per tick
     * @param dx way to it
     * @param dz way to it
     * @param rise blocks its chest is above the archer's eyes
     * @return yaw and pitch in degrees
     */
    public static double[] aim(double d, double vx, double vz, double dx, double dz, double rise) {
        double time = flight(d);
        double ax = dx + vx * time * 0.85;
        double az = dz + vz * time * 0.85;
        double far = Math.hypot(ax, az);
        time = flight(far);
        // What gravity takes over that time, seen from the string.
        double drop = 0.025 * time * time * (1 - 0.0035 * time);
        return new double[] {yaw(ax, az), -Math.toDegrees(Math.atan2(rise - 0.45 + drop, far))};
    }

    /** Ticks a full draw needs for a distance: an arrow starts at 2.6 blocks per tick and loses a hundredth in each. */
    private static double flight(double d) {
        double share = Math.min(0.95, d / 260);
        return -Math.log(1 - share) / 0.01005;
    }

    /** Runs for the own edge of the field. */
    private Motion leave(Soldier s, Order order) {
        Force f = forces[s.side()];
        if (s.steed == null) {
            s.brain.rest();
            s.fighter().guard(s.broken ? false : s.cover > 0, false);
        } else {
            s.brain.rest();
        }
        double dx = f.edgeX() - s.x + (s.seed % 41 - 20) * 1.1 * -f.faceZ();
        double dz = f.edgeZ() - s.z + (s.seed % 41 - 20) * 1.1 * f.faceX();
        if (-dx * f.faceX() - dz * f.faceZ() < 3) {
            // Nobody who has come this far stops to be looked at: on, and straight away from all of it.
            dx = -f.faceX();
            dz = -f.faceZ();
        }
        double d = Math.hypot(dx, dz);
        if (s.steed != null) {
            return gallop(s, dx, dz, 1);
        }
        double v = s.pace() * (order == Order.RETREAT && !s.broken ? 1.1 : 1.3);
        return press(s, dx / d * v, dz / d * v, yaw(dx, dz), 0.7);
    }

    /** Straight to a place, around everybody. */
    Motion walk(Soldier s, double tx, double tz, double haste) {
        double dx = tx - s.x;
        double dz = tz - s.z;
        double d = Math.max(0.01, Math.hypot(dx, dz));
        double v = Math.min(d, s.pace() * haste);
        return press(s, dx / d * v, dz / d * v, yaw(dx, dz), 0.75);
    }

    /** Where they are, looking somewhere. */
    Motion stay(Soldier s, double yaw) {
        return press(s, 0, 0, yaw, 0.7);
    }

    /** In line, for a turn at the ladders. */
    Motion wait(Soldier s) {
        double back = works.v(s.x, s.z);
        if (back > -9) {
            return walk(s, works.x(works.u(s.x, s.z), -12), works.z(works.u(s.x, s.z), -12), 1);
        }
        s.fighter().guard(s.fighter().loadout().shield().isPresent(), false);
        s.brain.rest();
        return back < -14 ? walk(s, works.x(works.u(s.x, s.z), -12), works.z(works.u(s.x, s.z), -12), 1.1) : stay(s, yaw(works.faceX(), works.faceZ()));
    }

    private Motion press(Soldier s, double mx, double mz, double yaw, double room) {
        return press(s, mx, mz, yaw, 0, room);
    }

    /** Adds the elbows of everybody around: nobody walks through anybody. */
    private Motion press(Soldier s, double mx, double mz, double yaw, double pitch, double room) {
        double px = 0;
        double pz = 0;
        for (Force f : forces) {
            for (Soldier o : f.soldiers) {
                if (o == s || !o.up() || o.deck != s.deck || o.on != null) {
                    continue;
                }
                double dx = s.x - o.x;
                double dz = s.z - o.z;
                double want = o.steed != null ? Math.max(room, 1.35) : f.side() == s.side() ? room : 0.75;
                double d2 = dx * dx + dz * dz;
                if (d2 >= want * want) {
                    continue;
                }
                double d = Math.sqrt(d2);
                if (d < 1e-4) {
                    double a = s.seed;
                    dx = Math.cos(a);
                    dz = Math.sin(a);
                    d = 1;
                }
                double k = (want - d) / want * 0.16;
                px += dx / d * k;
                pz += dz / d * k;
            }
        }
        double x = mx + px;
        double z = mz + pz;
        double v = Math.hypot(x, z);
        double most = Math.max(Math.hypot(mx, mz), 0.1) * 1.05;
        if (v > most) {
            x *= most / v;
            z *= most / v;
        }
        // Elbows give way, shoulders do not: however much they all want the same enemy, nobody goes on into a friend.
        for (Soldier o : forces[s.side()].soldiers) {
            double dx = s.x - o.x;
            double dz = s.z - o.z;
            double d2 = dx * dx + dz * dz;
            if (o == s || d2 >= SHOULDERS * SHOULDERS || d2 < 1e-8 || !o.up() || o.deck != s.deck || o.on != null) {
                continue;
            }
            double into = (x * dx + z * dz) / d2;
            if (into < 0) {
                x -= into * dx;
                z -= into * dz;
            }
        }
        return new Motion(x, z, yaw, pitch, yaw, Math.hypot(x, z) > s.pace() * 1.1);
    }

    // ---- riders

    private Motion ride(Soldier s, Order order) {
        Soldier foe = begun ? s.foe : null;
        boolean bow = s.fighter().loadout().weapon().type() == WeaponClass.BOW;
        if (bow && s.arrows <= 0) {
            world.draw(s, true);
            bow = false;
        }
        if (foe == null || order != Order.CHARGE && s.distance(foe) > (bow ? VOLLEY : 11)) {
            s.wheel = 0;
            s.pressed = 0;
            if (order == Order.CHARGE) {
                Motion m = hunt(s);
                return gallop(s, m.x(), m.z(), m.x() == 0 && m.z() == 0 ? 0 : 0.7);
            }
            s.brain.rest();
            double dx = s.group.placeX(s) - s.x;
            double dz = s.group.placeZ(s) - s.z;
            double d = Math.hypot(dx, dz);
            if (d < 0.9) {
                return gallop(s, s.group.faceX, s.group.faceZ, 0);
            }
            return gallop(s, dx, dz, Math.min(0.75, 0.1 + d * 0.07));
        }
        double d = s.distance(foe);
        if (bow) {
            return circle(s, foe, d);
        }
        if (s.wheel > 0) {
            s.wheel--;
            strike(s, foe, d);
            double dx = s.overX - s.x;
            double dz = s.overZ - s.z;
            if (Math.hypot(dx, dz) < 4) {
                s.wheel = 0;
            }
            return looking(gallop(s, dx, dz, 1), s, foe, d);
        }
        if (foe.steed != null && d < 5 && !s.fighter().loadout().weapon().couched()) {
            return beside(s, foe, d);
        }
        if (s.gait < 0.1 && d < 4.5) {
            if (++s.pressed > 70) {
                // Out of the press, to come again with a run.
                s.pressed = 0;
                away(s, 15, true);
                return gallop(s, s.overX - s.x, s.overZ - s.z, 1);
            }
            return brawl(s, foe, d);
        }
        strike(s, foe, d);
        double heading = Math.toRadians(s.heading);
        double off = Math.abs(Math.IEEEremainder(yaw(foe.x - s.x, foe.z - s.z) - s.heading, 360));
        if (d < 2.3 || d < 8 && off > 65 && s.gait > 0.15) {
            s.ridden = foe;
            s.overX = s.x - Math.sin(heading) * 17;
            s.overZ = s.z + Math.cos(heading) * 17;
            s.wheel = 70;
        }
        double time = Math.min(20, d / Math.max(0.2, s.gait));
        double dx = foe.x + foe.vx * time * 0.8 - s.x;
        double dz = foe.z + foe.vz * time * 0.8 - s.z;
        return looking(gallop(s, dx, dz, off > 70 && d > 8 ? 0.55 : 1), s, foe, d);
    }

    /** Back towards one's own people, or straight on. */
    private void away(Soldier s, double far, boolean home) {
        Force f = forces[s.side()];
        double heading = Math.toRadians(s.heading);
        double hx = home ? -f.faceX() : -Math.sin(heading);
        double hz = home ? -f.faceZ() : Math.cos(heading);
        double side = (s.seed & 1) == 0 ? 0.6 : -0.6;
        s.overX = s.x + (hx - hz * side) * far;
        s.overZ = s.z + (hz + hx * side) * far;
        s.wheel = 90;
    }

    /** Rider against rider: knee to knee, at whatever pace the other sets. */
    private Motion beside(Soldier s, Soldier foe, double d) {
        s.brain.think(new Senses(Math.max(0.1, d - 0.7), foe.fighter(), foe.angle(s.x, s.z), true, true));
        double a = Math.toRadians(foe.heading);
        double fx = -Math.sin(a);
        double fz = Math.cos(a);
        double side = (s.x - foe.x) * fz - (s.z - foe.z) * fx >= 0 ? 1.55 : -1.55;
        // A place at the other's stirrup, a little ahead of where it is now.
        double dx = foe.x + fz * side + fx * (0.6 + foe.gait * 6) - s.x;
        double dz = foe.z - fx * side + fz * (0.6 + foe.gait * 6) - s.z;
        double wish = Math.clamp((foe.gait + (Math.hypot(dx, dz) - 0.6 - foe.gait * 6) * 0.06) / s.steed.speed(), 0.05, 1);
        return looking(gallop(s, dx, dz, wish), s, foe, d);
    }

    /** From the saddle, standing. */
    private Motion brawl(Soldier s, Soldier foe, double d) {
        Steps w = s.brain.think(new Senses(Math.max(0.1, d - 0.5), foe.fighter(), foe.angle(s.x, s.z), true, true));
        double dx = foe.x - s.x;
        double dz = foe.z - s.z;
        return looking(gallop(s, dx, dz, w.forward() > 0.2 && d > 2 ? 0.25 : 0), s, foe, d);
    }

    /** A blow in passing, begun early enough to land when the horse has carried it there. */
    private void strike(Soldier s, Soldier foe, double d) {
        var f = s.fighter();
        if (couched(s)) {
            s.brain.rest();
            return;
        }
        if (f.act() == Act.READY && !f.isExhausted()) {
            var move = f.loadout().weapon().moves().light(Direction.NONE, 0);
            double closing = Math.max(0, s.gait);
            double reach = 1.1 + f.loadout().weapon().reach();
            if (d < reach + closing * (move.activeStart() + 1) && s.angle(foe.x, foe.z) < 100) {
                f.press(Direction.NONE);
            }
        }
        f.release();
    }

    /** Horse archers never close in: they ride around their enemy and shoot. */
    private Motion circle(Soldier s, Soldier foe, double d) {
        Steps ignored = s.brain.think(new Senses(Math.max(8, d), foe.fighter(), 180, true, true));
        s.steps = ignored;
        double dx = foe.x - s.x;
        double dz = foe.z - s.z;
        double n = Math.max(0.01, d);
        double way = (s.seed & 1) == 0 ? 1 : -1;
        double in = Math.clamp((d - 19) / 8, -1, 1);
        double gx = dx / n * in + dz / n * way * (1.1 - Math.abs(in));
        double gz = dz / n * in - dx / n * way * (1.1 - Math.abs(in));
        Motion m = gallop(s, gx, gz, 0.75);
        double[] aim = aim(d, foe.vx - s.vx, foe.vz - s.vz, dx, dz, -0.8);
        return new Motion(m.x(), m.z(), aim[0], aim[1], m.heading(), m.run());
    }

    /**
     * @param s a rider
     * @return whether they ride with their lance lowered: fast enough, and with somebody to point it at
     */
    public static boolean couched(Soldier s) {
        return s.steed != null && s.gait > 0.2 && s.wheel == 0 && s.foe != null && s.fighter().loadout().weapon().couched() && s.distance(s.foe) < 16;
    }

    private static Motion looking(Motion m, Soldier s, Soldier foe, double d) {
        double to = yaw(foe.x - s.x, foe.z - s.z);
        double off = Math.clamp(Math.IEEEremainder(to - m.heading(), 360), -115, 115);
        double pitch = Math.toDegrees(Math.atan2(foe.steed != null ? 0.1 : 0.95, Math.max(1, d)));
        return new Motion(m.x(), m.z(), d < 14 ? m.heading() + off : m.heading(), d < 6 ? pitch : 0, m.heading(), m.run());
    }

    /** Turns the horse as far as its speed allows and gives it its head. */
    private Motion gallop(Soldier s, double dx, double dz, double wish) {
        double heading = s.heading;
        double n = Math.hypot(dx, dz);
        if (n > 1e-4) {
            // Around friends rather than over them.
            double ax = 0;
            double az = 0;
            for (Soldier o : forces[s.side()].soldiers) {
                double ox = s.x - o.x;
                double oz = s.z - o.z;
                double e = Math.hypot(ox, oz);
                if (o != s && o.up() && e < 2.6 && e > 1e-3) {
                    ax += ox / e * (2.6 - e) / 2.6;
                    az += oz / e * (2.6 - e) / 2.6;
                }
            }
            double want = yaw(dx / n + ax * 0.7, dz / n + az * 0.7);
            double off = Math.abs(Math.IEEEremainder(want - heading, 360));
            heading = Gallop.turn(heading, want, s.gait);
            if (off > 50) {
                wish = Math.min(wish, off > 110 ? 0.28 : 0.5);
            }
        }
        double v = Gallop.speed(s.steed, s.gait, wish);
        s.heading = heading;
        double a = Math.toRadians(heading);
        return new Motion(-Math.sin(a) * v, Math.cos(a) * v, heading, 0, heading, v > Gallop.CHARGE);
    }

    /** @return everybody of both sides who set foot on the field */
    public List<Soldier> everybody() {
        List<Soldier> out = new ArrayList<>(forces[0].soldiers);
        out.addAll(forces[1].soldiers);
        return out;
    }

    RandomGenerator random() {
        return random;
    }
}
