package dev.dynasty.mod.client.fx;

import dev.dynasty.mod.client.combat.Feel;
import dev.dynasty.mod.combat.net.SiegeFx;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Walls and gates that break: stone dust that rolls over the ground, chips, splinters, and a floor that trembles. */
public final class Ruin {
    private static final int DUST = 0x9A9184;
    private static final int PALE = 0xBDB5A6;
    private static final int EARTH = 0x7E6C54;

    private Ruin() {
    }

    /** Registers the receiver. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SiegeFx.TYPE, (fx, context) -> show(context.client(), fx));
    }

    private static void show(Minecraft client, SiegeFx fx) {
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            return;
        }
        double far = client.player.position().distanceTo(fx.at());
        BlockState stone = level.getBlockState(net.minecraft.core.BlockPos.containing(fx.at().subtract(fx.way().normalize().scale(0.8))));
        BlockState grey = stone.isAir() || !stone.isSolid() ? Blocks.STONE_BRICKS.defaultBlockState() : stone;
        double size = Math.max(0.4, fx.way().length());
        switch (fx.kind()) {
            case IMPACT -> {
                chips(level, grey, fx.at(), fx.way(), 46, 0.42);
                puff(fx.at(), fx.way(), 9, 1.1, PALE, DUST, 46);
                chips(level, Blocks.COBBLESTONE.defaultBlockState(), fx.at(), fx.way(), 18, 0.55);
                Feel.shake((float) (3.2 * near(far, 70)));
            }
            case COLLAPSE -> {
                Vec3 to = fx.way().normalize();
                Vec3 along = new Vec3(-to.z, 0, to.x);
                RandomSource r = Motes.random();
                for (int i = 0; i < 5 * size + 2; i++) {
                    Vec3 at = fx.at().add(along.scale((r.nextDouble() - 0.5) * 7)).add(0, (r.nextDouble() - 0.6) * 5, 0);
                    chips(level, i % 2 == 0 ? grey : Blocks.COBBLESTONE.defaultBlockState(), at, to, 26, 0.3);
                    puff(at, to, 5, 1.7, PALE, DUST, 80);
                }
                // What has fallen pushes the air out along the ground, to both sides of the wall.
                for (int way = -1; way <= 1; way += 2) {
                    for (int i = Motes.share(9 * size); i > 0; i--) {
                        Vec3 at = fx.at().add(along.scale((r.nextDouble() - 0.5) * 8)).add(to.scale(way * (1.5 + r.nextDouble() * 2))).add(0, -2.5 - r.nextDouble() * 2, 0);
                        Motes.cloud(at).size(1.8 + r.nextDouble(), 5 + 2.5 * r.nextDouble()).ease(0.4).tint(PALE, EARTH).fly(to.scale(way * (0.12 + 0.14 * r.nextDouble()))).drag(0.955).lift(0.0009)
                                .roll(r.nextDouble() * Math.TAU, (r.nextDouble() - 0.5) * 0.02).strength(0.62, 0.08).life(90 + r.nextInt(60));
                    }
                }
                Feel.shake((float) (5 * Math.min(1.2, size) * near(far, 110)));
            }
            case RAM -> {
                chips(level, Blocks.DARK_OAK_PLANKS.defaultBlockState(), fx.at(), fx.way(), 26, 0.34);
                puff(fx.at(), fx.way(), 4, 0.7, PALE, EARTH, 34);
                Feel.shake((float) (2.4 * near(far, 42)));
            }
            case GATE -> {
                for (int i = 0; i < 6; i++) {
                    RandomSource r = Motes.random();
                    Vec3 at = fx.at().add((r.nextDouble() - 0.5) * 3, r.nextDouble() * 3.4 - 1, (r.nextDouble() - 0.5) * 3);
                    chips(level, i % 3 == 2 ? Blocks.IRON_BARS.defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState(), at, fx.way(), 34, 0.5);
                }
                puff(fx.at(), fx.way(), 16, 1.6, PALE, EARTH, 70);
                Feel.shake((float) (4.5 * near(far, 70)));
            }
            case THUD -> {
                chips(level, grey, fx.at(), fx.way(), 12, 0.18);
                puff(fx.at(), fx.way(), 4, 0.8, PALE, EARTH, 32);
                Feel.shake((float) (1.4 * near(far, 24)));
            }
            case STONE -> {
                chips(level, Blocks.COBBLESTONE.defaultBlockState(), fx.at(), new Vec3(0, 1, 0), 20, 0.3);
                puff(fx.at(), new Vec3(0, 0.4, 0), 3, 0.6, PALE, EARTH, 26);
                Feel.shake((float) (1.8 * near(far, 14)));
            }
        }
    }

    private static double near(double far, double carries) {
        double k = Math.max(0, 1 - far / carries);
        return k * k;
    }

    /** Pieces of whatever it was, thrown one way. */
    private static void chips(ClientLevel level, BlockState of, Vec3 at, Vec3 way, int n, double hard) {
        RandomSource r = Motes.random();
        Vec3 w = way.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : way.normalize();
        for (int i = Motes.share(n); i > 0; i--) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, of), true, true, at.x + (r.nextDouble() - 0.5) * 1.6, at.y + (r.nextDouble() - 0.5) * 1.6, at.z + (r.nextDouble() - 0.5) * 1.6,
                    w.x * hard * r.nextDouble() * 9 + r.nextGaussian() * 1.4, w.y * hard * 5 + r.nextDouble() * 3.2, w.z * hard * r.nextDouble() * 9 + r.nextGaussian() * 1.4);
        }
    }

    private static void puff(Vec3 at, Vec3 way, int n, double size, int first, int last, int life) {
        RandomSource r = Motes.random();
        Vec3 w = way.lengthSqr() < 1e-6 ? Vec3.ZERO : way.normalize();
        for (int i = Motes.share(n); i > 0; i--) {
            Vec3 from = at.add(r.nextGaussian() * 0.5 * size, r.nextGaussian() * 0.5 * size, r.nextGaussian() * 0.5 * size);
            Motes.cloud(from).size(size * (0.7 + 0.6 * r.nextDouble()), size * (2 + 1.4 * r.nextDouble())).ease(0.45).tint(first, last)
                    .fly(w.scale(0.03 + 0.1 * r.nextDouble()).add(r.nextGaussian() * 0.02, 0.01 + 0.03 * r.nextDouble(), r.nextGaussian() * 0.02)).drag(0.94).lift(0.0006)
                    .roll(r.nextDouble() * Math.TAU, (r.nextDouble() - 0.5) * 0.03).strength(0.6, 0.06).life(life + r.nextInt(life / 2));
        }
    }
}
