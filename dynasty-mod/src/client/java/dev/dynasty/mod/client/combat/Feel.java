package dev.dynasty.mod.client.combat;

import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyParticles;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.net.CombatFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Makes a blow felt: sparks and splinters, a held breath, a jolt of the view. */
public final class Feel {
    private static float jolt;
    private static float joltBefore;
    private static float side = 1;

    private Feel() {
    }

    static void tick() {
        joltBefore = jolt;
        jolt *= 0.55F;
    }

    /**
     * @param partial share of the tick that has passed
     * @return degrees the view is knocked down (negative: up)
     */
    public static float pitch(float partial) {
        return Mth.lerp(partial, joltBefore, jolt) * scale();
    }

    /**
     * @param partial share of the tick that has passed
     * @return degrees the view is knocked sideways
     */
    public static float yaw(float partial) {
        return Mth.lerp(partial, joltBefore, jolt) * 0.45F * side * scale();
    }

    /** Goes by the game's own setting for being shaken, for those whom it makes ill. */
    private static float scale() {
        return Minecraft.getInstance().options.damageTiltStrength().get().floatValue();
    }

    private static void jolt(float degrees, RandomSource random) {
        jolt = degrees;
        side = random.nextBoolean() ? 1 : -1;
    }

    /**
     * Shakes the view.
     *
     * @param degrees how hard; what is hardly felt is left out
     */
    public static void shake(float degrees) {
        if (degrees > 0.15F && degrees > Math.abs(jolt)) {
            jolt(Math.min(degrees, 6), RandomSource.create());
        }
    }

    static void show(Minecraft client, CombatFx fx) {
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            return;
        }
        RandomSource r = level.getRandom();
        Entity attacker = level.getEntity(fx.attacker());
        Entity victim = level.getEntity(fx.victim());
        boolean mine = attacker == client.player && !fx.missile();
        boolean me = victim == client.player;
        if (mine) {
            OwnFight.met(fx.kind());
        }
        Vec3 away = attacker != null ? fx.at().subtract(attacker.getEyePosition()).normalize() : new Vec3(0, 0.2, 0);
        switch (fx.kind()) {
            case FLESH -> {
                burst(level, DynastyParticles.BLOOD, fx.at(), away.scale(0.16), 0.11, fx.heavy() ? 16 : 9);
                jolt(mine ? fx.heavy() ? 1.6F : 0.8F : me ? fx.heavy() ? 4 : 2.2F : 0, mine || me, r);
            }
            case BLOCK -> {
                Vec3 at = guard(victim, fx.at());
                boolean wood = victim instanceof LivingEntity l && l.getOffhandItem().getItem() instanceof ShieldItem;
                burst(level, wood ? DynastyParticles.SPLINTER : DynastyParticles.SPARK, at, away.scale(-0.1), 0.13, fx.heavy() ? 14 : 8);
                if (wood) {
                    burst(level, DynastyParticles.SPARK, at, away.scale(-0.1), 0.15, 3);
                }
                jolt(fx.heavy() ? 2.4F : 1.2F, mine || me, r);
            }
            case PERFECT -> {
                Vec3 at = guard(victim, fx.at());
                burst(level, DynastyParticles.SPARK, at, away.scale(-0.08), 0.3, 26);
                level.addParticle(DynastyParticles.GLINT, at.x, at.y, at.z, 0, 0, 0);
                jolt(mine ? -3.5F : 1, mine || me, r);
            }
            case BROKEN -> {
                Vec3 at = guard(victim, fx.at());
                burst(level, DynastyParticles.SPLINTER, at, away.scale(0.1), 0.2, 20);
                burst(level, DynastyParticles.SPARK, at, away.scale(0.1), 0.2, 8);
                jolt(me ? 5 : 1.6F, mine || me, r);
            }
            case WALL -> {
                burst(level, DynastyParticles.SPARK, fx.at(), away.scale(-0.12), 0.12, 7);
                jolt(0.8F, mine, r);
            }
            case SEAR -> jolt(me ? 3 : 0.8F, mine || me, r);
            case WARNING -> {
                if (attacker != client.player) {
                    level.addParticle(DynastyParticles.GLINT, fx.at().x, fx.at().y + 0.45, fx.at().z, 0, 0, 0);
                }
            }
        }
        float hold = switch (fx.kind()) {
            case FLESH -> fx.heavy() ? 1.8F : 1.2F;
            case BLOCK -> 1.2F;
            case PERFECT, BROKEN -> 2.2F;
            default -> 0;
        };
        if (hold > 0 && !fx.missile()) {
            still(attacker, hold);
            still(victim, hold);
        }
    }

    private static void jolt(float degrees, boolean felt, RandomSource random) {
        if (felt) {
            jolt(degrees, random);
        }
    }

    private static void still(Entity who, float ticks) {
        if (who != null && Combat.fights(who) && Onlookers.of(who) instanceof Onlooker o) {
            o.impact(ticks, o.clock(0));
        }
    }

    /** Where shield or blade is: a little ahead of the one who holds it. */
    private static Vec3 guard(Entity victim, Vec3 at) {
        if (victim == null) {
            return at;
        }
        Vec3 look = Vec3.directionFromRotation(0, victim.getYHeadRot());
        return victim.position().add(look.scale(0.55)).add(0, Math.clamp(at.y - victim.getY(), 0.9, 1.5), 0);
    }

    private static void burst(ClientLevel level, SimpleParticleType kind, Vec3 at, Vec3 drift, double spread, int count) {
        RandomSource r = level.getRandom();
        for (int i = 0; i < count; i++) {
            level.addParticle(kind, at.x, at.y, at.z, drift.x + r.nextGaussian() * spread, drift.y + r.nextGaussian() * spread * 0.8 + 0.05,
                    drift.z + r.nextGaussian() * spread);
        }
    }
}
