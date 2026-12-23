package dev.dynasty.mod.client.combat;

import dev.dynasty.combat.anim.Clip;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyParticles;
import dev.dynasty.mod.combat.DynastySounds;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Everyday work heard and seen: sparks fly from the anvil, earth from the hoe. */
final class Craft {
    private static final String STRIKE = "strike";
    private static final double HEARD = 18;
    /** Ticks after which the trunk lands in each of the deaths. */
    private static final int[] LANDS = {12, 12, 20};

    private Craft() {
    }

    /**
     * Follows somebody at work, tick by tick.
     *
     * @param who who works
     * @param pastime animation of the work
     * @param ticks ticks since they began
     */
    static void work(LivingEntity who, String pastime, int ticks) {
        Clip clip = Combat.content().rules().clips().get(pastime);
        if (clip == null || !clip.hasMarker(STRIKE)) {
            return;
        }
        double since = ticks / 20.0 % clip.length() - clip.marker(STRIKE);
        if (since < 0 || since >= 0.05 || who.distanceToSqr(Minecraft.getInstance().gameRenderer.mainCamera().position()) > HEARD * HEARD) {
            return;
        }
        Vec3 ahead = Vec3.directionFromRotation(0, who.getYRot());
        switch (pastime) {
            case "work_hammer" -> {
                sound(who, DynastySounds.HAMMER, 0.55F);
                spray(who.level(), DynastyParticles.SPARK, who.position().add(ahead.scale(0.8)).add(0, 1.04, 0), 9, 0.16, 0.12);
            }
            case "work_field" -> {
                sound(who, DynastySounds.HOE, 0.4F);
                Vec3 at = who.position().add(ahead.scale(1.1));
                BlockState earth = who.level().getBlockState(BlockPos.containing(at).below());
                if (!earth.isAir()) {
                    spray(who.level(), new BlockParticleOption(ParticleTypes.BLOCK, earth), at.add(0, 0.08, 0), 6, 0.08, 0.12);
                }
            }
            case "work_sweep" -> sound(who, DynastySounds.BROOM, 0.25F);
            default -> { }
        }
    }

    /** @return which of the three deaths somebody dies, from 0 */
    static int death(LivingEntity who) {
        return who.getId() % 3;
    }

    /**
     * A dying body is heard as it meets the ground.
     *
     * @param who who dies
     * @param ticks ticks since they were struck down
     */
    static void fall(LivingEntity who, int ticks) {
        if (ticks == LANDS[death(who)]) {
            sound(who, DynastySounds.FALL, 0.8F);
        }
    }

    private static void sound(LivingEntity who, SoundEvent sound, float volume) {
        who.level().playLocalSound(who.getX(), who.getY() + 1, who.getZ(), sound, SoundSource.NEUTRAL, volume, 0.94F + who.getRandom().nextFloat() * 0.12F, false);
    }

    private static void spray(Level level, ParticleOptions what, Vec3 at, int count, double spread, double up) {
        RandomSource r = level.getRandom();
        for (int i = 0; i < count; i++) {
            level.addParticle(what, at.x, at.y, at.z, r.nextGaussian() * spread, up * (0.4 + r.nextDouble()), r.nextGaussian() * spread);
        }
    }
}
