package dev.dynasty.mod.combat;

import dev.dynasty.mod.DynastyMod;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

/** What flies when blades meet something. */
public final class DynastyParticles {
    /** Steel on steel. */
    public static final SimpleParticleType SPARK = particle("spark");
    /** Steel in wood. */
    public static final SimpleParticleType SPLINTER = particle("splinter");
    /** Steel in flesh. */
    public static final SimpleParticleType BLOOD = particle("blood");
    /** A flash of light on a blade: a heavy blow is coming, or a perfect block. */
    public static final SimpleParticleType GLINT = particle("glint");

    private DynastyParticles() {
    }

    /** Registers everything. */
    public static void register() {
        // Loading the class is enough.
    }

    private static SimpleParticleType particle(String name) {
        return Registry.register(BuiltInRegistries.PARTICLE_TYPE, DynastyMod.id(name), FabricParticleTypes.simple());
    }
}
