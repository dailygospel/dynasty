package dev.dynasty.mod.client.render;

import dev.dynasty.mod.combat.DynastyParticles;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;

/** Something small that flies off when a blade meets something. */
final class Fleck extends SingleQuadParticle {
    private enum Kind {
        SPARK(0.8F, 0.1F, 9, true), SPLINTER(0.9F, 0.11F, 22, false), BLOOD(0.95F, 0.09F, 16, false), GLINT(0, 0.55F, 6, true);

        private final float weight;
        private final float size;
        private final int life;
        private final boolean bright;

        Kind(float weight, float size, int life, boolean bright) {
            this.weight = weight;
            this.size = size;
            this.life = life;
            this.bright = bright;
        }
    }

    private final Kind kind;
    private final float spin;

    private Fleck(Kind kind, ClientLevel level, double x, double y, double z, double vx, double vy, double vz, TextureAtlasSprite sprite,
                  RandomSource random) {
        super(level, x, y, z, sprite);
        this.kind = kind;
        xd = vx;
        yd = vy;
        zd = vz;
        gravity = kind.weight;
        friction = kind == Kind.GLINT ? 0 : 0.92F;
        hasPhysics = kind != Kind.GLINT;
        quadSize = kind.size * (kind == Kind.GLINT ? 1 : 0.6F + 0.8F * random.nextFloat());
        lifetime = kind == Kind.GLINT ? kind.life : kind.life / 2 + random.nextInt(kind.life);
        roll = kind == Kind.GLINT ? 0 : random.nextFloat() * 6.28F;
        oRoll = roll;
        spin = kind == Kind.SPLINTER ? (random.nextFloat() - 0.5F) * 0.9F : kind == Kind.GLINT ? 0.12F : 0;
    }

    static void register() {
        register(DynastyParticles.SPARK, Kind.SPARK);
        register(DynastyParticles.SPLINTER, Kind.SPLINTER);
        register(DynastyParticles.BLOOD, Kind.BLOOD);
        register(DynastyParticles.GLINT, Kind.GLINT);
    }

    private static void register(SimpleParticleType type, Kind kind) {
        ParticleProviderRegistry.getInstance().register(type, sprites -> (options, level, x, y, z, vx, vy, vz, random) ->
                new Fleck(kind, level, x, y, z, vx, vy, vz, sprites.get(random), random));
    }

    @Override
    public void tick() {
        oRoll = roll;
        super.tick();
        if (!onGround) {
            roll += spin;
        }
    }

    @Override
    public float getQuadSize(float partial) {
        float t = Math.clamp((age + partial) / lifetime, 0, 1);
        return quadSize * switch (kind) {
            case SPARK -> 1 - t;
            // Opens at once, closes slowly.
            case GLINT -> t < 0.25F ? t * 4 : (1 - t) * 1.33F;
            default -> t < 0.7F ? 1 : (1 - t) / 0.3F;
        };
    }

    @Override
    protected int getLightCoords(float partial) {
        return kind.bright ? LightCoordsUtil.FULL_BRIGHT : super.getLightCoords(partial);
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }
}
