package dev.dynasty.mod.entity;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Direction;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.brain.Brain;
import dev.dynasty.combat.brain.Senses;
import dev.dynasty.combat.brain.Steps;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.magic.Repertoire;
import java.util.EnumSet;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/** Hands a person over to its {@link Brain} while it has an enemy: eyes, legs and hands. */
final class FightGoal extends Goal {
    /** Closer than this it fights; further away it only follows. */
    private static final double ENGAGE = 6.5;
    /** Whoever runs away has to be caught up with this close, by those who run after people for a living. */
    private static final double CAUGHT = 2.6;
    /** Blocks per tick away from somebody that count as running from them. */
    private static final double FLEEING = 0.12;
    private static final float TURN = 24;
    /** In the middle of a cut nobody turns fast, so that stepping aside works. */
    private static final float CUTTING_TURN = 4;

    private final HumanoidNpc self;
    private Brain brain;
    /** What they can throw; null for nearly everybody. */
    private Repertoire magic;
    private int sight;
    private boolean clear;
    private boolean turn;
    private int repath;

    FightGoal(HumanoidNpc self) {
        this.self = self;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = self.getTarget();
        return t != null && t.isAlive() && !self.isPermanentlyInvulnerable() && !(t instanceof HumanoidNpc n && n.isPermanentlyInvulnerable());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        if (brain == null) {
            brain = new Brain(fighter(), self.role().temper(), RandomGenerator.of("L64X128MixRandom"));
            magic = Repertoire.of(self);
        }
        // Whoever is not trained to fight in the saddle in a crowd gets off for a brawl.
        self.stopRiding();
        self.setAggressive(true);
        self.cry();
        sight = 0;
    }

    @Override
    public void stop() {
        brain.rest();
        self.setAggressive(false);
        self.getNavigation().stop();
    }

    private Fighter fighter() {
        return Combat.of(self).fighter();
    }

    @Override
    public void tick() {
        LivingEntity foe = self.getTarget();
        if (foe == null) {
            return;
        }
        Fighter me = fighter();
        double dx = foe.getX() - self.getX();
        double dz = foe.getZ() - self.getZ();
        double distance = Math.hypot(dx, dz);
        boolean bow = me.loadout().weapon().type() == WeaponClass.BOW;
        if (--sight <= 0) {
            sight = 5;
            clear = self.getSensing().hasLineOfSight(foe) && (!bow || lane(foe));
            turn = bow || Turns.mayAttack(self, foe);
        }
        face(me, foe, distance, bow);
        boolean level = Math.abs(foe.getY() - self.getY()) < 2.5;
        double haste = self.purpose().haste();
        Vec3 away = foe.getKnownMovement();
        boolean flees = haste > 0 && (away.x * dx + away.z * dz) / Math.max(distance, 0.01) > FLEEING;
        if (magic != null) {
            magic.tick(distance, clear);
            if (magic.isShaping() || magic.keepsAway() && clear && distance > Repertoire.NEAR && distance < Repertoire.STAND) {
                aloof(me, foe, distance, dx, dz);
                return;
            }
        }
        // Out of sight, out of reach or on another floor: walk there first.
        if (!bow && (distance > (flees ? CAUGHT : ENGAGE) || !level) || !clear && distance > 2) {
            // Far from anybody's blade there are still arrows.
            Fighter archer = clear && Combat.fights(foe) ? Combat.of(foe).fighter() : null;
            brain.think(new Senses(distance, archer, Combat.angle(foe, self.position()), false, false));
            if (me.act() == Act.DODGE) {
                self.getNavigation().stop();
                dash(me, dx / Math.max(distance, 0.01), dz / Math.max(distance, 0.01));
                repath = 0;
                return;
            }
            if (--repath <= 0 || self.getNavigation().isDone()) {
                repath = 10;
                self.getNavigation().moveTo(foe, me.pace() * (haste > 0 && (flees || distance > ENGAGE) ? self.pace(haste) : distance > 9 ? 1.35 : 1.1));
            }
            return;
        }
        self.getNavigation().stop();
        Fighter other = Combat.fights(foe) ? Combat.of(foe).fighter() : null;
        // A giant's arms are longer than the brain, which thinks in weapons, would believe.
        double gap = distance - self.berth();
        Steps steps = brain.think(new Senses(gap, other, Combat.angle(foe, self.position()), clear, turn));
        if (me.act() == Act.DODGE) {
            dash(me, dx / Math.max(distance, 0.01), dz / Math.max(distance, 0.01));
            return;
        }
        double speed = self.role().speed() * 0.95 * me.pace() * (steps.run() ? 1.3 : 1);
        double left = steps.left();
        if (!safe(0, left) && !safe(steps.forward(), left)) {
            left = 0;
        }
        double forward = steps.forward() < 0 && !safe(steps.forward(), 0) ? 0 : steps.forward();
        if (self.berth() > 0 && crowded() && safe(-1, 0)) {
            forward = -1;
        }
        self.feet(forward, left, speed);
        if (self.horizontalCollision && forward > 0 && self.onGround()) {
            self.getJumpControl().jump();
        }
    }

    /** A mage lets nobody come close: they stand while they shape a spell, and give ground between two. */
    private void aloof(Fighter me, LivingEntity foe, double distance, double dx, double dz) {
        self.getNavigation().stop();
        repath = 0;
        Fighter other = Combat.fights(foe) ? Combat.of(foe).fighter() : null;
        Steps steps = brain.think(new Senses(distance, other, Combat.angle(foe, self.position()), false, false));
        if (me.act() == Act.DODGE) {
            dash(me, dx / Math.max(distance, 0.01), dz / Math.max(distance, 0.01));
        } else if (magic.isShaping()) {
            self.feet(0, 0, 0);
        } else {
            double left = safe(0, steps.left()) ? steps.left() * 0.6 : 0;
            self.feet(distance < Repertoire.STAND * 0.6 && safe(-1, 0) ? -0.7 : 0, left, self.role().speed() * 0.8 * me.pace());
        }
    }

    /** Whether anybody it fights, not only the one it looks at, stands under its chin. */
    private boolean crowded() {
        double near = 1.2 + self.berth();
        return !self.level().getEntitiesOfClass(LivingEntity.class, self.getBoundingBox().inflate(near),
                e -> e != self && e.isAlive() && self.isEnemy(e) && Math.hypot(e.getX() - self.getX(), e.getZ() - self.getZ()) < near).isEmpty();
    }

    private void face(Fighter me, LivingEntity foe, double distance, boolean bow) {
        if (me.act() == Act.STAGGER || me.act() == Act.REEL || self.isDeadOrDying()) {
            return;
        }
        Vec3 at = foe.getEyePosition().subtract(0, bow ? 0.35 : 0.5, 0);
        double lift = 0;
        if (bow) {
            // Leads the target and allows for the drop.
            double time = distance / (DynastyArrow.SPEED * 0.97);
            Vec3 v = foe.getKnownMovement();
            at = at.add(v.x * time * 0.7, 0, v.z * time * 0.7);
            lift = 0.025 * time * time;
        }
        double dx = at.x - self.getX();
        double dz = at.z - self.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(at.y + lift - self.getEyeY(), Math.hypot(dx, dz)));
        float limit = me.isCutting() ? CUTTING_TURN : TURN;
        float next = HumanoidNpc.turn(self.getYRot(), yaw, limit);
        self.setYRot(next);
        self.yBodyRot = next;
        self.setYHeadRot(next);
        self.setXRot(HumanoidNpc.turn(self.getXRot(), pitch, limit));
    }

    private void dash(Fighter me, double fx, double fz) {
        if (me.actTick() < 7) {
            Direction to = me.dodging();
            double v = Fighter.DODGE_DISTANCE / 7;
            self.setDeltaMovement((fx * to.forward() + fz * to.left()) * v, self.getDeltaMovement().y, (fz * to.forward() - fx * to.left()) * v);
        }
        self.feet(0, 0, 0);
    }

    /** No comrade in the arrow's way. */
    private boolean lane(LivingEntity foe) {
        Vec3 from = self.getEyePosition();
        Vec3 to = foe.getEyePosition().subtract(0, 0.4, 0);
        return self.level().getEntitiesOfClass(HumanoidNpc.class, self.getBoundingBox().expandTowards(to.subtract(from)).inflate(0.5),
                n -> n != self && n != foe && !self.isEnemy(n) && n.isAlive() && n.getBoundingBox().inflate(0.35).clip(from, to).isPresent()).isEmpty();
    }

    /** Whether there is ground to step on in a direction relative to the look. */
    private boolean safe(double forward, double left) {
        if (forward == 0 && left == 0) {
            return true;
        }
        double yaw = Math.toRadians(self.getYRot());
        double x = -Math.sin(yaw) * forward + Math.cos(yaw) * left;
        double z = Math.cos(yaw) * forward + Math.sin(yaw) * left;
        double n = Math.hypot(x, z);
        PathType type = self.getNavigation().getNodeEvaluator()
                .getPathType(self, BlockPos.containing(self.getX() + x / n, self.getY() + 0.5, self.getZ() + z / n));
        return type == PathType.WALKABLE || type == PathType.OPEN
                && !self.level().getBlockState(BlockPos.containing(self.getX() + x / n, self.getY() - 1.5, self.getZ() + z / n)).isAir();
    }
}
