package dev.dynasty.mod.client.fx;

import dev.dynasty.combat.Role;
import dev.dynasty.mod.client.fx.Glow.Cell;
import dev.dynasty.mod.combat.DynastyParticles;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.net.CombatFx;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;

/** What flies when blades meet something: sparks, splinters, blood, dust. Everything goes the way the blade went. */
public final class Clash {
    private static final int HOT = 0xFFF1C4;
    private static final int COOLING = 0xF0641A;
    /** So many clouds hang over a battle at once at most. They are large and see-through, and a shader pack lights every layer of them anew. */
    private static final int CLOUDS = 90;
    private static final int CLOUDS_LIT = 28;
    /** Squared blocks beyond which nobody can tell one cloud from another. */
    private static final double HAZY = 48 * 48;
    private static final Set<String> STEEL = Set.of("mail", "plate");

    private Clash() {
    }

    private static RandomSource r() {
        return Motes.random();
    }

    private static Vec3 ball(double radius) {
        RandomSource r = r();
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(radius);
    }

    private static double angle() {
        return r().nextDouble() * Math.TAU;
    }

    /**
     * Shows how a blow was met.
     *
     * @param level world
     * @param fx what happened
     * @param victim who was struck; null if nobody
     * @param away from the attacker's eyes to the place
     * @param way where the blade was going
     */
    public static void show(ClientLevel level, CombatFx fx, Entity victim, Vec3 away, Vec3 way) {
        switch (fx.kind()) {
            case FLESH -> flesh(level, victim, wound(victim, fx.at(), away), away, way, fx.heavy());
            case BLOCK -> {
                Vec3 at = guard(victim, fx.at());
                if (victim instanceof LivingEntity l && l.getOffhandItem().getItem() instanceof ShieldItem) {
                    wood(level, at, away, way, fx.heavy() ? 14 : 8);
                    sparks(level, at, away, way, 6, 0.1);
                } else {
                    flash(at, fx.heavy() ? 0.8 : 0.55);
                    sparks(level, at, away, way, fx.heavy() ? 30 : 18, 0.13);
                }
            }
            case PERFECT -> {
                Vec3 at = guard(victim, fx.at());
                flash(at, 1.4);
                Motes.light(Cell.RING, at).size(0.08, 1.15).ease(3).tint(0xFFFFFF, 0xFFC27A).strength(0.75, 0.02).life(7);
                sparks(level, at, away, way, 54, 0.24);
                level.addParticle(DynastyParticles.GLINT, at.x, at.y, at.z, 0, 0, 0);
            }
            case BROKEN -> {
                Vec3 at = guard(victim, fx.at());
                flash(at, 0.9);
                Motes.light(Cell.RING, at).size(0.1, 1.4).ease(3).tint(0xFFE6C0, 0x8A5A30).strength(0.5, 0.02).life(8);
                wood(level, at, away.scale(-1), way, 22);
                sparks(level, at, away.scale(-1), way, 24, 0.2);
            }
            case WALL -> {
                sparks(level, fx.at(), away, way, 14, 0.1);
                Vec3 in = fx.at().add(away.scale(0.1));
                chips(level, BlockPos.containing(in), fx.at(), away.scale(-0.08), 7);
                Motes.mist(Cell.SMOKE, fx.at()).fly(away.scale(-0.03)).drag(0.9).size(0.1, 0.42).roll(angle(), 0.02).tint(0xA8A296, 0x8A857B).strength(0.4, 0.1).life(16);
            }
            case LANCE -> {
                flash(fx.at(), 0.7);
                wood(level, fx.at(), away.scale(-0.6), way, 46);
                burst(level, DynastyParticles.SPLINTER, fx.at(), way.scale(0.34).add(0, 0.12, 0), 0.2, 24);
            }
            case SEAR -> {
            }
            case WARNING -> {
                if (level.getEntity(fx.attacker()) != Minecraft.getInstance().player) {
                    level.addParticle(DynastyParticles.GLINT, fx.at().x, fx.at().y + 0.45, fx.at().z, 0, 0, 0);
                }
            }
        }
    }

    // ---- steel

    private static void flash(Vec3 at, double size) {
        Motes.light(Cell.GLOW, at).size(0.75 * size, size).tint(HOT, COOLING).strength(0.5, 0.02).life(4);
        Motes.light(Cell.STAR, at).size(0.95 * size, 0.1).tint(0xFFFFFF, HOT).roll(angle(), 0.08).strength(1, 0.02).life(4);
    }

    /** Glowing shavings: fast at first, then falling, leaping once from the ground. */
    private static void sparks(ClientLevel level, Vec3 at, Vec3 away, Vec3 way, int count, double spread) {
        double g = ground(level, at);
        for (int i = Motes.share(count); i > 0; i--) {
            double v = 0.4 + r().nextDouble();
            Vec3 d = way.scale(0.2 * v).add(away.scale(-0.09 * v)).add(ball(spread * v)).add(0, 0.05, 0);
            Motes.light(Cell.EMBER, at).fly(d).drag(0.9).lift(-0.022).floor(g).size(0.016 + 0.014 * r().nextDouble(), 0.006).streak(0.75).tint(HOT, COOLING)
                    .strength(1, 0.01).life(6 + r().nextInt(14));
        }
    }

    private static void wood(ClientLevel level, Vec3 at, Vec3 away, Vec3 way, int count) {
        burst(level, DynastyParticles.SPLINTER, at, way.scale(0.1).add(away.scale(-0.08)), 0.11, count);
        for (int i = Motes.share(3); i > 0; i--) {
            Motes.mist(Cell.SMOKE, at.add(ball(0.12))).fly(ball(0.03).add(away.scale(-0.03))).drag(0.88).size(0.12, 0.5).ease(1.6).roll(angle(), 0.02)
                    .tint(0xB49C78, 0x8E7D62).strength(0.38, 0.08).life(14 + r().nextInt(8));
        }
    }

    // ---- flesh

    /** Rules know where a blade enters; the eye looks for it in the middle of the body, on the side it was struck from. */
    private static Vec3 wound(Entity victim, Vec3 at, Vec3 away) {
        if (victim == null) {
            return at;
        }
        double tall = victim.getBbHeight();
        double y = victim.getY() + Math.clamp(at.y - victim.getY(), tall * 0.58, tall * 0.88);
        Vec3 flat = new Vec3(away.x, 0, away.z).normalize().scale(-0.32 * victim.getBbWidth() / 0.6);
        return at.lerp(new Vec3(victim.getX() + flat.x, y, victim.getZ() + flat.z), 0.7);
    }

    private static void flesh(ClientLevel level, Entity victim, Vec3 at, Vec3 away, Vec3 way, boolean heavy) {
        boolean drowned = victim instanceof HumanoidNpc n && n.role().side() == Role.Side.DROWNED;
        boolean clad = victim instanceof HumanoidNpc n && STEEL.contains(n.role().armour().id());
        int fresh = drowned ? 0x9CCBDD : 0x9A1712;
        int late = drowned ? 0x3C6C80 : 0x4A0706;
        double k = heavy ? 1.5 : 1;
        double g = ground(level, at);
        // The cut itself: a line of light that closes at once.
        Motes.light(Cell.EMBER, at.subtract(way.scale(0.12))).fly(way.scale(0.09 * k)).drag(0.62).size(0.035 * k, 0.008).streak(9).tint(0xFFFFFF, drowned ? 0x9CDCF5 : 0xFF8A66)
                .strength(1, 0.02).life(5);
        Motes.light(Cell.STAR, at).size(0.34 * k, 0.05).tint(0xFFFFFF, drowned ? 0x9CDCF5 : 0xFFB59A).roll(angle(), 0).strength(0.75, 0.02).life(3);
        if (clad) {
            sparks(level, at, away, way, heavy ? 16 : 9, 0.1);
        }
        for (int i = Motes.share(heavy ? 6 : 3); i > 0; i--) {
            Motes.mist(Cell.SMOKE, at.add(ball(0.06))).fly(way.scale(0.07 * r().nextDouble()).add(away.scale(0.04)).add(ball(0.02))).drag(0.86).lift(-0.002)
                    .size(0.06, 0.2 * k).ease(2).roll(angle(), 0.02).tint(fresh, late).strength(0.42, 0.04).life(9 + r().nextInt(6));
        }
        for (int i = Motes.share(heavy ? 26 : 14); i > 0; i--) {
            double v = 0.25 + r().nextDouble();
            Vec3 d = way.scale(0.17 * v * k).add(away.scale(0.05 * v)).add(ball(0.055)).add(0, 0.05, 0);
            Motes.mist(Cell.MOTE, at).fly(d).drag(0.94).lift(-0.026).floor(g).size(0.03 + 0.035 * r().nextDouble(), 0.02).streak(0.5).tint(fresh, late)
                    .strength(1, 0.01).life(12 + r().nextInt(14));
        }
        if (!drowned) {
            burst(level, DynastyParticles.BLOOD, at, way.scale(0.12).add(away.scale(0.05)), 0.07, heavy ? 8 : 4);
        }
    }

    // ---- the ground

    /**
     * Feet that push off.
     *
     * @param who whose feet
     * @param drift where the dust goes
     * @param strength 1 for a leap
     */
    public static void scuff(LivingEntity who, Vec3 drift, double strength) {
        if (!who.onGround()) {
            return;
        }
        BlockPos below = who.getOnPos();
        int[] dust = dust(who.level() instanceof ClientLevel l ? l : null, below);
        for (int i = Motes.share(8 * strength); i > 0; i--) {
            double a = angle();
            Motes.cloud(who.position().add(Math.cos(a) * 0.3, 0.08, Math.sin(a) * 0.3)).fly(drift.x + Math.cos(a) * 0.03, 0.015, drift.z + Math.sin(a) * 0.03)
                    .drag(0.88).size(0.16, 0.6 * strength + 0.16).ease(1.7).roll(angle(), 0.02).tint(dust[0], dust[1]).strength(0.42, 0.1).life(16 + r().nextInt(10));
        }
        if (who.level() instanceof ClientLevel level) {
            chips(level, below, who.position().add(0, 0.1, 0), drift.add(0, 0.05, 0), (int) (6 * strength));
        }
    }

    /**
     * A hoof comes down: a puff, and at a gallop whatever it tears out of the ground.
     *
     * @param horse whose hoof
     * @param ahead how far before the middle of the horse, in blocks
     * @param speed blocks per tick the horse runs
     */
    public static void hoof(LivingEntity horse, double ahead, double speed) {
        if (!(horse.level() instanceof ClientLevel level) || !horse.onGround() || speed < 0.16) {
            return;
        }
        double yaw = Math.toRadians(horse.getYRot());
        Vec3 way = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        double k = Math.clamp((speed - 0.12) / 0.4, 0.15, 1);
        Vec3 at = horse.position().add(way.scale(ahead)).add(way.z * r().nextGaussian() * 0.16, 0.08, -way.x * r().nextGaussian() * 0.16);
        BlockPos below = horse.getOnPos();
        int[] dust = dust(level, below);
        for (int i = Motes.share(3.2 * k); i > 0; i--) {
            Motes.cloud(at.add(ball(0.12))).fly(way.scale(speed * 0.22).add(ball(0.02)).add(0, 0.02 + 0.02 * k, 0)).drag(0.9).size(0.2, 0.45 + 0.8 * k).ease(1.6)
                    .roll(angle(), 0.015).tint(dust[0], dust[1]).strength(0.34 + 0.3 * k, 0.1).life(24 + r().nextInt(20));
        }
        if (speed > 0.3) {
            // Clods fly up behind and overtake nobody.
            chips(level, below, at, way.scale(-0.05).add(0, 0.1 + 0.12 * k, 0), Motes.share(3 * k));
        }
        var me = Minecraft.getInstance().player;
        if (me != null && horse != me.getVehicle()) {
            dev.dynasty.mod.client.combat.Feel.rumble((float) (1.1 * k / Math.max(1.5, me.position().distanceTo(at))));
        }
    }

    /**
     * What hangs in the air where many people fight.
     *
     * @param who one of them
     */
    public static void haze(LivingEntity who) {
        boolean lit = ShaderPacks.inUse();
        var me = Minecraft.getInstance().player;
        if (me == null || me.distanceToSqr(who) > HAZY || Motes.hazes() >= (lit ? CLOUDS_LIT : CLOUDS)) {
            return;
        }
        if (who.level() instanceof ClientLevel level && who.onGround() && Motes.share(1) > 0) {
            int[] dust = dust(level, who.getOnPos());
            // Fewer of them are thicker.
            Motes.haze(who.position().add(ball(0.5)).add(0, 0.35, 0)).fly(r().nextGaussian() * 0.012, 0.006, r().nextGaussian() * 0.012).drag(0.985).size(0.9, 2.6).ease(1.5)
                    .roll(angle(), 0.004).tint(dust[0], dust[1]).strength(lit ? 0.38 : 0.28, 0.3).life(70 + r().nextInt(50));
        }
    }

    /**
     * A heavy blow that ends near the ground.
     *
     * @param who who struck
     * @param tip where the blade ends
     * @param strength 1 for the heaviest weapons
     */
    public static void slam(LivingEntity who, Vec3 tip, double strength) {
        if (!(who.level() instanceof ClientLevel level)) {
            return;
        }
        double g = ground(level, tip.add(0, 0.5, 0));
        if (tip.y - g > 0.75) {
            return;
        }
        Vec3 at = new Vec3(tip.x, g + 0.05, tip.z);
        BlockPos below = BlockPos.containing(at.x, g - 0.1, at.z);
        int[] dust = dust(level, below);
        int n = Motes.share(24 * strength);
        for (int i = 0; i < n; i++) {
            double a = i * Math.TAU / n + r().nextDouble() * 0.2;
            double v = (0.12 + 0.1 * r().nextDouble()) * (0.5 + 0.5 * strength);
            Motes.cloud(at.add(Math.cos(a) * 0.15, 0.08, Math.sin(a) * 0.15)).fly(Math.cos(a) * v, 0.02 + 0.02 * r().nextDouble(), Math.sin(a) * v)
                    .drag(0.84).size(0.18, 0.85 * strength).ease(1.7).roll(angle(), 0.02).tint(dust[0], dust[1]).strength(0.55, 0.06).life(20 + r().nextInt(16));
        }
        for (int i = Motes.share(4 * strength); i > 0; i--) {
            Motes.cloud(at.add(ball(0.15))).fly(ball(0.015).add(0, 0.07, 0)).drag(0.88).size(0.2, 0.9 * strength).ease(1.6).roll(angle(), 0.015)
                    .tint(dust[0], dust[1]).strength(0.5, 0.06).life(24 + r().nextInt(12));
        }
        chips(level, below, at, new Vec3(0, 0.16, 0), (int) (26 * strength));
        sparks(level, at, new Vec3(0, -1, 0), new Vec3(0, 0.6, 0), 8, 0.1);
        var me = Minecraft.getInstance().player;
        if (me != null) {
            dev.dynasty.mod.client.combat.Feel.shake((float) (5 * strength / Math.max(1.6, me.position().distanceTo(at))));
        }
    }

    /** Crumbs of whatever a block is made of. */
    private static void chips(ClientLevel level, BlockPos pos, Vec3 at, Vec3 drift, int count) {
        BlockState state = level.getBlockState(pos);
        if (state.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        var kind = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < count; i++) {
            Vec3 p = at.add(ball(0.18));
            level.addParticle(kind, p.x, Math.max(p.y, at.y), p.z, drift.x + r().nextGaussian() * 0.1, drift.y + r().nextDouble() * 0.12, drift.z + r().nextGaussian() * 0.1);
        }
    }

    /** Colours of the dust that rises from a block. */
    private static int[] dust(ClientLevel level, BlockPos pos) {
        int c = level == null ? 0 : level.getBlockState(pos).getMapColor(level, pos).col;
        if (c == MapColor.GRASS.col) {
            // What hangs over a trampled meadow is not green.
            c = MapColor.DIRT.col;
        }
        if (c == 0) {
            c = 0x8F8A7E;
        }
        // Dust is paler and greyer than what it comes from.
        int red = mix(c >> 16 & 255, 0xA6);
        int green = mix(c >> 8 & 255, 0x9C);
        int blue = mix(c & 255, 0x8A);
        int first = red << 16 | green << 8 | blue;
        return new int[] {first, (red * 4 / 5) << 16 | (green * 4 / 5) << 8 | blue * 4 / 5};
    }

    private static int mix(int c, int with) {
        return (c * 2 + with * 3) / 5;
    }

    private static double ground(ClientLevel level, Vec3 at) {
        BlockPos.MutableBlockPos p = BlockPos.containing(at).mutable();
        for (int i = 0; i < 4; i++, p.move(Direction.DOWN)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) {
                return p.getY() + shape.max(Direction.Axis.Y) + 0.02;
            }
        }
        return Double.NEGATIVE_INFINITY;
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
        for (int i = 0; i < count; i++) {
            level.addParticle(kind, at.x, at.y, at.z, drift.x + r().nextGaussian() * spread, drift.y + r().nextGaussian() * spread * 0.8 + 0.05,
                    drift.z + r().nextGaussian() * spread);
        }
    }
}
