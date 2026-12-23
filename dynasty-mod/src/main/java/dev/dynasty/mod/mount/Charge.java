package dev.dynasty.mod.mount;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Outcome;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.battle.Field;
import dev.dynasty.combat.battle.Formation;
import dev.dynasty.combat.mounted.Impact;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.war.Service;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Horse against man: first the lance, if there is one, then the chest of the horse. */
public final class Charge {
    /** Slower than this nobody is hurt by a horse. */
    private static final double TROT = 0.14;
    /** From this speed on a rider lowers the lance. */
    private static final double COUCH = 0.2;
    /** How far a player's lance may stray from where they look, in degrees. */
    private static final double STEADY = 13;
    /** Points of harm it does to be thrown off. */
    private static final double FALL = 18;

    private Charge() {
    }

    /** Who was ridden down when. Kept with the horse for as long as it is loaded. */
    private static final Map<Warhorse, Map<LivingEntity, Integer>> RIDDEN = new java.util.WeakHashMap<>();

    /**
     * @param rider anybody
     * @return whether they ride with their lance lowered
     */
    public static boolean isCouched(LivingEntity rider) {
        if (!(rider.getVehicle() instanceof Warhorse h) || h.gait() < COUCH) {
            return false;
        }
        if (rider instanceof HumanoidNpc npc && npc.service() instanceof Service s) {
            return Field.couched(s.soldier());
        }
        return rider instanceof Player && weapon(rider) != null;
    }

    private static Weapon weapon(LivingEntity rider) {
        Weapon w = Combat.of(rider).fighter().loadout().weapon();
        return w.couched() ? w : null;
    }

    static void tick(Warhorse h) {
        LivingEntity rider = h.rider();
        if (rider == null || h.gait() < TROT) {
            RIDDEN.remove(h);
            return;
        }
        ServerLevel level = (ServerLevel) h.level();
        double a = Math.toRadians(h.getYRot());
        Vec3 way = new Vec3(-Math.sin(a), 0, Math.cos(a));
        if (isCouched(rider)) {
            lance(level, h, rider, way);
        }
        AABB ahead = h.getBoundingBox().inflate(1.2, 0, 1.2);
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, ahead, v -> v != rider && v.getVehicle() == null && !(v instanceof Warhorse) && Combat.mayStrike(rider, v))) {
            double dx = v.getX() - h.getX();
            double dz = v.getZ() - h.getZ();
            double along = dx * way.x + dz * way.z;
            double beside = dx * way.z - dz * way.x;
            if (along < 0 || along > 1.5 || Math.abs(beside) > 0.85) {
                continue;
            }
            Map<LivingEntity, Integer> before = RIDDEN.computeIfAbsent(h, k -> new HashMap<>());
            if (h.tickCount - before.getOrDefault(v, -Impact.AGAIN) < Impact.AGAIN) {
                continue;
            }
            before.put(v, h.tickCount);
            trample(level, h, rider, v, way, beside);
        }
    }

    private static void lance(ServerLevel level, Warhorse h, LivingEntity rider, Vec3 way) {
        LivingEntity best = null;
        double near = Impact.LANCE;
        Vec3 look = rider instanceof Player ? Vec3.directionFromRotation(0, rider.getYRot()) : way;
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, h.getBoundingBox().inflate(Impact.LANCE), v -> v != rider && v != h && Combat.mayStrike(rider, v))) {
            Vec3 to = new Vec3(v.getX() - h.getX(), 0, v.getZ() - h.getZ());
            double d = to.length();
            if (d > near || d < 0.3) {
                continue;
            }
            double off = Math.toDegrees(Math.acos(Math.clamp(to.dot(look) / d, -1, 1)));
            // Somebody near fills more of the sight than somebody far.
            double room = rider instanceof Player ? STEADY + Math.toDegrees(Math.atan2(v.getBbWidth() / 2, d)) : Impact.AIM;
            if (off < room && (!(v instanceof Warhorse mount) || mount.rider() == null)) {
                best = v;
                near = d;
            }
        }
        if (best == null) {
            return;
        }
        Vec3 moves = best.getVehicle() instanceof Warhorse m ? Vec3.directionFromRotation(0, m.getYRot()).scale(m.gait()) : best.getKnownMovement();
        double closing = h.gait() - moves.dot(way);
        Weapon lance = weapon(rider);
        Blow blow = Impact.lance(lance, h.steed(), closing, Combat.angle(best, h.position()));
        Vec3 at = best.position().add(0, best.getBbHeight() * 0.68, 0).subtract(way.scale(best.getBbWidth() / 2));
        Outcome o = Combat.strike(best, blow, rider, rider, at);
        if (o.result() == Outcome.Result.EVADED) {
            return;
        }
        level.playSound(null, at.x, at.y, at.z, DynastySounds.LANCE, rider.getSoundSource(), 1.3F, 0.94F + level.getRandom().nextFloat() * 0.12F);
        Combat.splinter(level, at, way);
        if (!best.isPassenger() && best.isAlive()) {
            best.setDeltaMovement(best.getDeltaMovement().add(way.x * closing * 1.3, 0.14, way.z * closing * 1.3));
            best.syncVelocity = true;
        } else if (closing > 0.62 && o.result() != Outcome.Result.BLOCKED && best.isAlive() && best.getVehicle() instanceof Warhorse mount) {
            // Lance against lance, at full tilt: out of the saddle.
            best.stopRiding();
            thrown(level, best, mount);
        }
        if (rider instanceof HumanoidNpc npc) {
            if (npc.service() != null) {
                npc.service().battle().broke(npc);
            }
        } else if (rider instanceof Player p) {
            p.getCooldowns().addCooldown(p.getItemInHand(InteractionHand.MAIN_HAND), 30);
        }
    }

    private static void trample(ServerLevel level, Warhorse h, LivingEntity rider, LivingEntity v, Vec3 way, double beside) {
        boolean braced = false;
        if (Combat.fights(v)) {
            Fighter f = Combat.of(v).fighter();
            boolean wall = v instanceof HumanoidNpc npc && npc.service() != null && npc.service().soldier().group() != null
                    && npc.service().soldier().group().formation() == Formation.WALL;
            braced = f.act() == Act.GUARD && wall && Combat.angle(v, h.position()) < 70;
        }
        double gait = h.gait();
        Vec3 at = v.position().add(0, 0.9, 0);
        Combat.strike(v, Impact.trample(h.steed(), gait, Combat.angle(v, h.position())), rider, h, at);
        level.playSound(null, at.x, at.y, at.z, DynastySounds.TRAMPLE, rider.getSoundSource(), 1, 0.9F + level.getRandom().nextFloat() * 0.2F);
        if (v instanceof HumanoidNpc npc && npc.service() != null) {
            npc.service().soldier().shake(10 - 2 * npc.service().soldier().tier());
        }
        if (v.isAlive()) {
            double out = beside > 0 ? 1 : -1;
            v.setDeltaMovement(way.x * gait * 0.9 + way.z * out * 0.2, 0.1, way.z * gait * 0.9 - way.x * out * 0.2);
            v.syncVelocity = true;
        }
        if (braced) {
            Combat.wound(level, h, v, 26);
        }
        h.check(Impact.kept(h.steed(), braced));
    }

    /**
     * Somebody lost their horse under them.
     *
     * @param level level
     * @param rider who fell
     * @param horse what they fell from
     */
    static void thrown(ServerLevel level, LivingEntity rider, Warhorse horse) {
        double a = Math.toRadians(horse.getYRot());
        rider.setDeltaMovement(-Math.sin(a) * horse.gait() * 0.8, 0.2, Math.cos(a) * horse.gait() * 0.8);
        rider.syncVelocity = true;
        if (Combat.fights(rider)) {
            Combat.of(rider).fighter().fall();
        }
        rider.hurtServer(level, level.damageSources().fall(), (float) (FALL / Combat.POINTS));
        if (rider instanceof HumanoidNpc npc && npc.service() != null) {
            npc.service().soldier().mount(null);
            npc.service().soldier().shake(12);
        }
        level.playSound(null, rider, DynastySounds.FALL, rider.getSoundSource(), 0.8F, 1);
    }
}
