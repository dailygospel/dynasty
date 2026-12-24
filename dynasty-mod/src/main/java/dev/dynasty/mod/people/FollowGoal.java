package dev.dynasty.mod.people;

import dev.dynasty.combat.mounted.Gallop;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Warhorse;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Goes with a leader, on foot or on horseback, each in a place of their own behind them. Where the ground is open they
 * keep pace in their place; where it is not they go where the leader went; and only whoever finds neither looks for a
 * path. Somebody who is truly lost turns up again behind the leader's back.
 */
final class FollowGoal extends Goal {
    /** Blocks from the leader after which nobody catches up any more, and after which they turn up again even if they are seen to. */
    private static final double LOST = 48;
    private static final double GONE = 72;
    /** People closer together than this get in each other's way. */
    private static final double ROOM = 1.5;
    private static final int CONTENT = 30;
    /** Blocks from their place at which somebody sets out for it, and at which they are there. */
    private static final double SET_OUT = 3.2;
    private static final double THERE = 0.7;
    /** Blocks per tick at which a leader is on their way, and not only stepping aside. */
    private static final double SETS_OUT = 0.12;
    private static final double REINED_IN = 1.6;
    /** Ticks the leader has to stand before somebody near them makes do with where they are. */
    private static final int MAKE_DO = 60;
    private static final double NEAR = 7;
    /** Ticks after which one looks back at how far one has come, blocks that count, and looks in vain after which there is no way. */
    private static final int LOOK_BACK = 40;
    private static final double CAME = 1.2;
    private static final int IN_VAIN = 4;
    private static final int HOPELESS = 8;
    /** Blocks that count as having got away, and ticks without doing so after which somebody is lost. */
    private static final double AWAY = 4;
    private static final int LINGER = 200;
    /** Another floor than the leader's, and looks back after which the stairs have taken too long. */
    private static final double FLOOR = 3;
    private static final int UPSTAIRS = 5;
    /** Ticks between two thoughts about the way, and between two searches for a path. */
    private static final int THINK = 4;
    private static final int SEARCH = 20;
    /** Ticks ahead for which the way to one's place has to be clear, and blocks one looks straight ahead at most. */
    private static final double FORESIGHT = 14;
    private static final double SIGHT = 26;
    /** Blocks from a footprint at which one has reached it. */
    private static final double HERE = 1.1;
    /** Blocks per tick: the best anybody makes on foot, and gained in a tick. */
    private static final double RUN = 0.42;
    private static final double GAIN = 0.03;
    private static final double SPUR = 0.02;
    private static final double REIN = 0.03;
    private static final float TURN = 16;
    /** How thick a door is, and blocks per tick at which one goes through it. */
    private static final double DOOR_LEAF = 0.1875;
    private static final double THROUGH = 0.18;
    /** Blocks from which somebody can open a door. */
    private static final double REACH = 1.8;
    /** On a path a horse goes at a trot at most. */
    private static final double TROT = 0.24;
    private static final double[][] PLACES = {{-1.6, -2.2}, {1.6, -2.2}, {-2.6, -3.8}, {2.6, -3.8}, {0, -4.2}, {0, -5.6}, {-1.5, -5.4}, {1.5, -5.4},
            {-3.4, -5.6}, {3.4, -5.6}, {-0.9, -7}, {0.9, -7}, {-2.5, -7.2}, {2.5, -7.2}, {-4.2, -7.4}, {4.2, -7.4}};

    /** How they find their way just now: straight to their place, along the leader's footsteps, or on a path. */
    private enum Way { STRAIGHT, TRAIL, PATH }

    private final HumanoidNpc self;
    private final ServerPlayer leader;
    private final Trail trail;
    private final int place;
    private final BooleanSupplier holds;
    private Way way = Way.STRAIGHT;
    /** The footprint they make for, and blocks from there to the leader. */
    private Vec3 print = Vec3.ZERO;
    private double beyond;
    /** Number of the footprint past which something stands in the way, such as a door that fell shut; a path has to lead beyond it. */
    private int barred = -1;
    /** Number of the last footprint they have come to: there is no going back from there, but on a path. */
    private int passed = -1;
    /** A door they have opened and not yet closed. */
    private BlockPos door;
    private Path path;
    private int think;
    private int search;
    /** Blocks per tick they mean to make on foot, and how fast their horse goes. */
    private Vec3 pace = Vec3.ZERO;
    private double gait;
    private int content;
    private Vec3 since;
    private int clock;
    private int vain;
    private int upstairs;
    /** Where they were when they last got away from somewhere, and ticks since. */
    private Vec3 haunt;
    private int lingers;

    FollowGoal(HumanoidNpc self, ServerPlayer leader, Trail trail, int place, BooleanSupplier holds) {
        this.self = self;
        this.leader = leader;
        this.trail = trail;
        this.place = place;
        this.holds = holds;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!leader.isAlive() || holds.getAsBoolean()) {
            return false;
        }
        // Whoever sees the leader set out does not wait until they are far ahead.
        double slack = trail.velocity().length() > SETS_OUT ? THERE : horse() == null ? SET_OUT : SET_OUT * 1.4;
        return away() > slack || --content <= 0 && isCrowded();
    }

    @Override
    public boolean canContinueToUse() {
        if (!leader.isAlive() || holds.getAsBoolean()) {
            return false;
        }
        if (trail.still() < 5 || (horse() == null ? pace.length() : gait) > 0.05) {
            return true;
        }
        boolean near = body().position().distanceTo(leader.position()) < (horse() == null ? NEAR : NEAR * 1.6);
        return flat(spot().subtract(body().position())).length() > (horse() == null ? THERE : REINED_IN) && !(near && trail.still() > MAKE_DO);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        think = 0;
        search = 0;
        path = null;
        barred = -1;
        passed = -1;
        way = Way.STRAIGHT;
        pace = flat(body().getDeltaMovement());
        gait = horse() == null ? 0 : horse().gait();
        since = null;
        clock = 0;
        vain = 0;
        upstairs = 0;
        haunt = null;
        lingers = 0;
    }

    @Override
    public void stop() {
        self.getNavigation().stop();
        self.setThreading(false);
        path = null;
        content = CONTENT;
    }

    private Warhorse horse() {
        return self.getVehicle() instanceof Warhorse h ? h : null;
    }

    /** Whoever's feet or hooves they are. */
    private Mob body() {
        Warhorse h = horse();
        return h == null ? self : h;
    }

    /** Whether somebody else who follows stands so close that neither can be spoken to. Whoever came later gives way. */
    private boolean isCrowded() {
        return !self.level().getEntitiesOfClass(HumanoidNpc.class, self.getBoundingBox().inflate(ROOM), n -> n != self && n.getId() < self.getId()
                && n.purpose() instanceof Retinue.Comrade c && c.leader() == leader && n.position().distanceTo(self.position()) < ROOM).isEmpty();
    }

    /** Their own place, right and behind of the way the leader goes. */
    private double[] rank() {
        double[] p = PLACES[place % PLACES.length].clone();
        if (self.isPassenger()) {
            // A horse takes up more of the road.
            p[0] *= 1.7;
            p[1] *= 1.8;
        }
        return p;
    }

    private Vec3 spot() {
        double yaw = Math.toRadians(trail.heading());
        double[] p = rank();
        return leader.position().add(-Math.sin(yaw) * p[1] + Math.cos(yaw) * p[0], 0, Math.cos(yaw) * p[1] + Math.sin(yaw) * p[0]);
    }

    private double away() {
        return Math.min(self.position().distanceTo(spot()), Math.max(0, self.position().distanceTo(leader.position()) - 1.6));
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z);
    }

    private static Vec3 limit(Vec3 v, double most) {
        double n = v.length();
        return n > most ? v.scale(most / n) : v;
    }

    @Override
    public void tick() {
        Mob body = body();
        if (isLost(body) && appear((ServerLevel) self.level(), self, leader, trail, vain >= HOPELESS || lingers > 2 * LINGER || body.distanceTo(leader) > GONE)) {
            start();
            pace = Vec3.ZERO;
            gait = 0;
            return;
        }
        search--;
        shut();
        if (--think <= 0 || way == Way.TRAIL && flat(print.subtract(body.position())).length() < HERE) {
            think = THINK;
            findWay(body);
        }
        Vec3 want = switch (way) {
            case STRAIGHT -> flat(trail.velocity()).add(eased(flat(spot().subtract(body.position())), horse() == null ? 0.1 : 0.045));
            case TRAIL -> along(print, body, beyond);
            case PATH -> null;
        };
        if (want == null) {
            onPath(body);
            return;
        }
        want = want.add(elbows(body));
        if (horse() == null) {
            walk(want);
        } else {
            ride(horse(), want);
        }
    }

    /** Hurries more the farther there is to go, and does not fidget about the last few inches. */
    private Vec3 eased(Vec3 way, double hurry) {
        double d = way.length();
        double slack = horse() == null ? 0.3 : 0.8;
        return d < slack ? Vec3.ZERO : way.scale((d - slack) / d * hurry);
    }

    /** Towards a place, so fast that they end up behind the leader and not beside them. */
    private Vec3 along(Vec3 to, Mob body, double rest) {
        Vec3 d = flat(to.subtract(body.position()));
        double n = Math.max(0.01, d.length());
        double[] p = rank();
        double gap = n + rest - Math.hypot(p[0], p[1]);
        double v = Math.max(0, trail.velocity().length() + (horse() == null ? 0.1 : 0.045) * gap);
        return d.scale(v / n);
    }

    /** Keeps clear of the others, and of the leader. */
    private Vec3 elbows(Mob body) {
        boolean rides = body != self;
        double room = rides ? 2.4 : 1.1;
        Vec3 push = Vec3.ZERO;
        for (Entity e : body.level().getEntities(body, body.getBoundingBox().inflate(room), e -> e != self && !e.isPassenger() && (e == leader || e == leader.getVehicle() || isComrade(e)))) {
            Vec3 off = flat(body.position().subtract(e.position()));
            double d = off.length();
            if (d < room && d > 0.01) {
                push = push.add(off.scale((room - d) / d * 0.08));
            }
        }
        return push;
    }

    private boolean isComrade(Entity e) {
        Entity who = e instanceof Warhorse h ? h.rider() : e;
        return who instanceof HumanoidNpc n && n.purpose() instanceof Retinue.Comrade c && c.leader() == leader;
    }

    private void findWay(Mob body) {
        double half = body.getBbWidth() / 2 + 0.05;
        double tall = body == self ? self.getBbHeight() : 2.6;
        Vec3 from = body.position();
        Vec3 spot = spot();
        Vec3 soon = spot.add(trail.velocity().scale(FORESIGHT));
        if (from.distanceTo(spot) < SIGHT && Straight.clear(self.level(), from, soon, half, tall)) {
            take(Way.STRAIGHT);
            return;
        }
        List<Vec3> steps = trail.steps();
        double left = steps.isEmpty() ? 0 : flat(steps.getLast().subtract(leader.position())).length();
        int last = steps.size();
        for (int i = steps.size() - 1; i >= 0 && trail.oldest() + i > passed; i--) {
            if (steps.get(i).distanceTo(from) < HERE) {
                passed = trail.oldest() + i;
            }
        }
        int stay = Math.max(passed - 1, way == Way.PATH && path != null && !path.isDone() ? barred + 1 : -1);
        for (int i = steps.size() - 1; i >= 0 && trail.oldest() + i > stay; i -= 1 + (steps.size() - i) / 5) {
            Vec3 p = steps.get(i);
            for (int k = i; k < last - 1; k++) {
                left += steps.get(k).distanceTo(steps.get(k + 1));
            }
            last = i + 1;
            if (from.distanceTo(p) < SIGHT && Straight.clear(self.level(), from, p, half, tall)) {
                if (left > 2 && flat(p.subtract(from)).length() < HERE) {
                    // They stand where the leader stood, and cannot go on as the leader did.
                    barred = trail.oldest() + i;
                    break;
                }
                print = p;
                beyond = left;
                take(Way.TRAIL);
                return;
            }
        }
        take(Way.PATH);
    }

    private void take(Way next) {
        if (way == Way.PATH && next != Way.PATH) {
            self.getNavigation().stop();
            path = null;
            pace = flat(body().getDeltaMovement());
        }
        way = next;
        self.setThreading(way == Way.PATH && horse() == null);
    }

    private void walk(Vec3 want) {
        double most = Math.min(RUN, Math.max(0.26, trail.velocity().length() * 1.3 + 0.04));
        pace = pace.add(limit(limit(want, most).subtract(pace), GAIN));
        double v = pace.length();
        if (v < 0.01) {
            self.feet(0, 0, 0);
            return;
        }
        if (v > 0.04) {
            float yaw = (float) Math.toDegrees(Math.atan2(-pace.x, pace.z));
            self.setYRot(HumanoidNpc.turn(self.getYRot(), yaw, TURN));
            self.yBodyRot = self.getYRot();
        }
        double a = Math.toRadians(self.getYRot());
        double fx = -Math.sin(a);
        double fz = Math.cos(a);
        self.feet((pace.x * fx + pace.z * fz) / v, (pace.x * fz - pace.z * fx) / v, v);
        if (self.isInWater()) {
            self.getJumpControl().jump();
        }
    }

    private void ride(Warhorse horse, Vec3 want) {
        double most = Math.max(horse.steed().speed(), trail.velocity().length() * 1.2 + 0.03);
        double v = Math.min(most, want.length());
        double heading = horse.getYRot();
        if (v > 0.03) {
            double to = Math.toDegrees(Math.atan2(-want.x, want.z));
            double off = Math.abs(Mth.wrapDegrees(to - heading));
            heading = Gallop.turn(heading, to, gait);
            // Whoever has to turn about slows down for it.
            v = Math.max(Math.min(v, 0.05), v * Math.max(0, Math.cos(Math.toRadians(Math.min(90, off * 1.2)))));
        } else {
            v = 0;
        }
        gait = Math.min(gait, horse.gait() + 0.05);
        gait += Math.clamp(v - gait, -REIN, SPUR);
        steer(horse, heading, gait);
    }

    private void steer(Warhorse horse, double heading, double v) {
        horse.getNavigation().stop();
        horse.drive(heading, v);
        self.setYRot(horse.getYRot());
    }

    /** Neither their place nor a footprint can be reached straight on. */
    private void onPath(Mob body) {
        if (search <= 0 && (path == null || path.isDone()) && (body.onGround() || body.isInWater())) {
            search = SEARCH;
            path = search(body);
        }
        if (path == null || path.isDone()) {
            pace = Vec3.ZERO;
            if (horse() != null) {
                gait = Math.max(0, gait - REIN);
                steer(horse(), horse().getYRot(), gait);
            }
            return;
        }
        if (path.getNextNodeIndex() > 0 && horse() == null && flat(path.getNextEntityPos(body).subtract(body.position())).length() < 0.4) {
            path.advance();
            if (path.isDone()) {
                return;
            }
        }
        if (horse() == null) {
            // Their own feet know the way, and their hands know about doors.
            open();
            Vec3 through = doorway();
            if (through != null) {
                self.getNavigation().stop();
                walk(through);
                return;
            }
            self.getNavigation().moveTo(path, body.distanceTo(leader) > 9 ? 1.4 : 1.1);
            return;
        }
        while (!path.isDone() && flat(path.getNextEntityPos(body).subtract(body.position())).length() < 0.9) {
            path.advance();
        }
        if (!path.isDone()) {
            Vec3 to = flat(path.getNextEntityPos(body).subtract(body.position()));
            ride(horse(), to.scale(TROT / Math.max(0.01, to.length())));
        }
    }

    /** Opens the door they are about to walk through, or stand in. */
    private void open() {
        for (BlockPos p : List.of(path.getNextNodePos(), self.blockPosition())) {
            BlockState state = self.level().getBlockState(p);
            if (state.getBlock() instanceof DoorBlock d && DoorBlock.isWoodenDoor(state) && self.position().distanceTo(Vec3.atBottomCenterOf(p)) < REACH) {
                if (!d.isOpen(state)) {
                    d.setOpen(self, self.level(), state, p, true);
                    door = p.immutable();
                }
                return;
            }
        }
    }

    /**
     * An open door still stands in its own way: whoever does not keep to the free side runs into its edge.
     *
     * @return which way to go, in blocks per tick; null if they are not in front of a door or in it
     */
    private Vec3 doorway() {
        int next = path.getNextNodeIndex();
        for (int i = Math.max(0, next - 1); i <= next; i++) {
            BlockPos p = path.getNodePos(i);
            BlockState state = self.level().getBlockState(p);
            if (!(state.getBlock() instanceof DoorBlock d) || !d.isOpen(state)) {
                continue;
            }
            AABB leaf = state.getCollisionShape(self.level(), p).bounds();
            boolean alongX = leaf.getXsize() > leaf.getZsize();
            double shift = (alongX ? leaf.minZ : leaf.minX) < 0.1 ? DOOR_LEAF / 2 : -DOOR_LEAF / 2;
            Vec3 off = self.position().subtract(Vec3.atBottomCenterOf(p));
            Vec3 on = i + 1 < path.getNodeCount() ? Vec3.atBottomCenterOf(path.getNodePos(i + 1)).subtract(Vec3.atBottomCenterOf(p)) : off.scale(-1);
            double sign = (alongX ? on.x : on.z) < 0 ? -1 : 1;
            double ahead = sign * (alongX ? off.x : off.z);
            double aside = (alongX ? off.z : off.x) - shift;
            if (ahead < -1.4 || ahead > 0.85 || Math.abs(aside) > 1.2) {
                continue;
            }
            // First level with the gap, then through it.
            double go = Math.abs(aside) > 0.08 && ahead < -0.75 ? 0 : THROUGH * sign;
            double slip = Math.clamp(-aside * 0.4, -0.12, 0.12);
            return alongX ? new Vec3(go, 0, slip) : new Vec3(slip, 0, go);
        }
        return null;
    }

    /** Closes it behind them, unless somebody comes after. */
    private void shut() {
        if (door == null || self.position().distanceTo(Vec3.atBottomCenterOf(door)) < REACH + 0.5) {
            return;
        }
        BlockState state = self.level().getBlockState(door);
        if (state.getBlock() instanceof DoorBlock d && d.isOpen(state)) {
            if (!self.level().getEntitiesOfClass(LivingEntity.class, new AABB(door).inflate(1.6)).isEmpty()) {
                return;
            }
            d.setOpen(self, self.level(), state, door, false);
        }
        door = null;
    }

    /** To the leader if there is a way, or else to where they went on from here, or passed closest. */
    private Path search(Mob body) {
        Path there = body.getNavigation().createPath(leader.blockPosition(), 1);
        if (there != null && there.canReach()) {
            return there;
        }
        List<Vec3> steps = trail.steps();
        int on = barred - trail.oldest();
        Vec3 to = on >= 0 && on < steps.size() ? steps.get(Math.min(steps.size() - 1, on + 3))
                : steps.stream().min(Comparator.comparingDouble(body::distanceToSqr)).orElse(null);
        Path back = to == null ? null : body.getNavigation().createPath(BlockPos.containing(to), 0);
        return back != null && back.canReach() ? back : there;
    }

    /** Whether there is no hope of their catching up on their own. Going on steadily is no reason to give up, however far behind. */
    private boolean isLost(Mob body) {
        double d = body.distanceTo(leader);
        if (since == null) {
            since = body.position();
        }
        // Up and down before a wall is no way forward either.
        if (haunt == null || d < NEAR || body.position().distanceTo(haunt) > AWAY) {
            haunt = body.position();
            lingers = 0;
        }
        lingers++;
        if (++clock >= LOOK_BACK) {
            boolean floor = Math.abs(body.getY() - leader.getY()) > FLOOR && trail.still() > LOOK_BACK;
            upstairs = floor ? upstairs + 1 : 0;
            vain = d > NEAR || floor ? body.position().distanceTo(since) < CAME ? vain + 1 : 0 : 0;
            if (vain > 0) {
                // This path leads nowhere, whatever it promised.
                path = null;
            }
            since = body.position();
            clock = 0;
        }
        return clock % 10 == 0 && (d > LOST || vain >= IN_VAIN || lingers > LINGER || upstairs >= UPSTAIRS);
    }

    /**
     * Puts somebody behind the leader, where nobody sees it happen: on the leader's own footsteps if they can be used.
     *
     * @param level level
     * @param who somebody
     * @param leader whom they follow
     * @param trail the leader's footsteps
     * @param anyway whether to do so even if somebody is looking
     * @return whether there was a place
     */
    static boolean appear(ServerLevel level, HumanoidNpc who, ServerPlayer leader, Trail trail, boolean anyway) {
        Entity moved = who.getVehicle() == null ? who : who.getVehicle();
        List<Vec3> steps = trail.steps();
        for (int i = steps.size() - 1; i >= 0; i--) {
            Vec3 p = steps.get(i);
            double d = p.distanceTo(leader.position());
            if (d > 7 && d < 30 && fits(level, moved, p) && Footing.unseen(level, p)) {
                put(who, moved, p, leader);
                return true;
            }
        }
        double yaw = Math.toRadians(leader.getYRot());
        for (int i = 0; i < 80; i++) {
            // First out of sight, then anywhere.
            boolean hidden = i < 40;
            if (!hidden && !anyway) {
                return false;
            }
            double a = yaw + Math.PI + (who.getRandom().nextDouble() - 0.5) * (1.2 + i % 40 * 0.12);
            double r = (hidden ? 7 : 3) + who.getRandom().nextDouble() * (hidden ? 9 : 5);
            BlockPos p = BlockPos.containing(leader.getX() - Math.sin(a) * r, leader.getY(), leader.getZ() + Math.cos(a) * r);
            for (int dy = 2; dy >= -3; dy--) {
                Vec3 at = Vec3.atBottomCenterOf(p.above(dy));
                if (fits(level, moved, at) && (!hidden || Footing.unseen(level, at) && Straight.clear(level, at, leader.position(), moved.getBbWidth() / 2, 2))) {
                    put(who, moved, at, leader);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean fits(ServerLevel level, Entity moved, Vec3 at) {
        BlockPos below = BlockPos.containing(at.x, at.y - 0.1, at.z);
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) && level.getFluidState(BlockPos.containing(at)).isEmpty()
                && level.noCollision(moved, moved.getDimensions(moved.getPose()).makeBoundingBox(at.add(0, 0.02, 0)));
    }

    private static void put(HumanoidNpc who, Entity moved, Vec3 at, ServerPlayer leader) {
        float yaw = (float) Math.toDegrees(Math.atan2(at.x - leader.getX(), leader.getZ() - at.z));
        moved.snapTo(at.x, at.y, at.z, yaw, 0);
        moved.setDeltaMovement(Vec3.ZERO);
        who.getNavigation().stop();
    }
}
