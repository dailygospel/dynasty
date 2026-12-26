package dev.dynasty.mod.client.fx;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Swing;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.client.combat.Feel;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.client.fx.Glow.Cell;
import dev.dynasty.mod.client.fx.Glow.Film;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.client.screen.Vow;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
import dev.dynasty.mod.magic.SpellBolt;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.magic.SpellSign;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Stages everything magical out of {@link Motes}: spells from the first gleam in the hand to the last ember, wards, bells and ghosts. */
public final class Spectacle {
    /** Blocks around the eye in which lamps and runes smoulder. */
    private static final int NEAR = 18;
    /** How many ticks before a body goes its dust rises, so that nobody sees it go. */
    private static final int SETTLE = 9;
    /** How many blocks are looked at each tick to find lamps and runes. */
    private static final int LOOKS = 420;

    private static ClientLevel level;

    private Spectacle() {
    }

    /** Registers everything. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SpellFx.TYPE, (fx, context) -> show(context.client(), fx));
        ClientTickEvents.END_CLIENT_TICK.register(Spectacle::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(Motes::submit);
        Halos.register();
    }

    private static RandomSource r() {
        return Motes.random();
    }

    static Vec3 ball(double radius) {
        RandomSource r = r();
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(radius);
    }

    private static Vec3 around(Vec3 c, double radius) {
        return c.add(ball(radius * Math.cbrt(r().nextDouble())));
    }

    static double angle() {
        return r().nextDouble() * Math.TAU;
    }

    /** The ground below, if it is near. */
    static double ground(Vec3 at) {
        BlockPos.MutableBlockPos p = BlockPos.containing(at).mutable();
        for (int i = 0; i < 5; i++, p.move(0, -1, 0)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) {
                return p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) + 0.02;
            }
        }
        return Double.NEGATIVE_INFINITY;
    }

    private static void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            Motes.clear();
            Halos.clear();
        }
        if (level == null || client.player == null || client.isPaused()) {
            return;
        }
        Motes.tick();
        for (Onlooker o : Onlookers.all()) {
            if (o.act() == Act.CAST) {
                gather(client, o);
            }
        }
        for (Entity e : level.entitiesForRendering()) {
            switch (e) {
                case SpellBolt b -> wake(b);
                case SpellSign s -> Arcana.burn(s);
                case Keepsake k -> invite(k);
                case HumanoidNpc n when n.deathTime == n.lies() - SETTLE -> settle(n);
                case HumanoidNpc n when n.isShielded() -> ward(n);
                case HumanoidNpc n when !n.role().breathes() && n.isAlive() -> seep(n);
                default -> {
                }
            }
        }
        Halos.tick(level);
        smoulder(client.gameRenderer.mainCamera().blockPosition());
    }

    // ---- casting

    /** Where a fighter's casting hand is right now. */
    private static Vec3 hand(Minecraft client, Onlooker o) {
        LivingEntity who = o.body();
        if (who == client.player && client.options.getCameraType().isFirstPerson()) {
            Vec3 look = who.getLookAngle();
            Vec3 left = new Vec3(0, 1, 0).cross(look).normalize();
            return who.getEyePosition().add(look.scale(0.85)).add(left.scale(0.3)).subtract(0, 0.2, 0);
        }
        double size = who instanceof HumanoidNpc n ? n.role().size() : 1;
        Vector3d p = Swing.hand(o.pose(1), Bone.HAND_L, new Swing.Stand(who.getX(), who.getY(), who.getZ(), o.facing(1), who.getXRot(), size));
        return new Vec3(p.x, p.y, p.z);
    }

    private static void gather(Minecraft client, Onlooker o) {
        double done = o.untilRelease();
        if (done < 0 || done > 1) {
            return;
        }
        Hues h = Hues.of(o.spell());
        LivingEntity who = o.body();
        boolean own = who == client.player && client.options.getCameraType().isFirstPerson();
        double k = (own ? 0.55 : 1) * (who instanceof HumanoidNpc n ? n.role().size() : 1);
        Vec3 at = hand(client, o);
        Motes.light(Cell.GLOW, at).with(who).size((own ? 0.4 : 0.5) * k * (0.4 + done), 0.5 * k).tint(h.body(), h.ember()).strength((own ? 0.6 : 1) * (0.4 + 0.4 * done), 0.3).life(3);
        Motes.light(Cell.EMBER, at).with(who).size((0.05 + 0.1 * done) * k, 0.03 * k).tint(h.core(), h.body()).strength(0.95, 0.2).life(3);
        if (!own || r().nextInt(3) == 0) {
            Motes.light(Cell.STAR, at).with(who).size((0.1 + 0.3 * done) * k, 0).tint(h.core(), h.body()).roll(angle(), 0.2).strength(0.7, 0.4).life(5);
        }
        // Light is drawn out of the air into the palm.
        for (int i = Motes.share(own ? 2.5 : 4); i > 0; i--) {
            Vec3 from = around(at, (own ? 0.42 : 0.9) * k);
            Cell c = h == Hues.FIRE ? Cell.EMBER : h == Hues.FROST ? Cell.FLAKE : h == Hues.LIGHT || h == Hues.STAR ? Cell.MOTE : h == Hues.WARD || h == Hues.SILVER ? Cell.SHARD : Cell.WISP;
            Motes.light(c, from).with(who).size((c == Cell.FLAKE || c == Cell.WISP || c == Cell.SHARD ? 0.07 : 0.035) * k, 0.01).tint(h.body(), h.core()).pull(at, 0.05, 0.05)
                    .drag(0.86).roll(angle(), 0.15).strength(0.9, 0.35).life(9);
        }
        if (h == Hues.FIRE) {
            // A flame stands in the palm and grows; sparks circle it.
            double tall = (0.2 + 0.34 * done) * k;
            Motes.fire(Film.FLAME, at.add(0, tall * 0.62, 0)).with(who).upright(1).size(tall, tall).tint(h.body(), h.body()).play(0.19, who.tickCount * 0.0625)
                    .strength(0.95, 0.01).life(2);
            double a = who.tickCount * 0.9;
            for (int i = 0; i < 2; i++, a += Math.PI) {
                Vec3 p = at.add(Math.cos(a) * 0.3 * k * (1.1 - done), 0.1 * k * Math.sin(a * 0.7), Math.sin(a) * 0.3 * k * (1.1 - done));
                Motes.light(Cell.EMBER, p).with(who).size(0.045 * k, 0.01).tint(h.core(), h.ember()).fly(0, 0.012 * k, 0).strength(1, 0.05).life(8);
            }
        } else if (h == Hues.FROST) {
            // Splinters of ice gather around the hand and turn ever faster.
            Motes.cloud(at).with(who).size(0.16 * k, 0.42 * k).tint(0xDDF2FF, 0xBFE2FF).fly(0, -0.012, 0).roll(angle(), 0.02).strength(0.3, 0.2).life(12);
            double a = who.tickCount * (0.35 + 0.5 * done);
            for (int i = 0; i < 4; i++, a += Math.PI / 2) {
                Vec3 p = at.add(Math.cos(a) * 0.26 * k, 0.06 * k * Math.sin(a * 2), Math.sin(a) * 0.26 * k);
                Motes.light(Cell.SHARD, p).with(who).size((0.05 + 0.11 * done) * k, 0.02 * k).tint(h.core(), h.body()).roll(-a, 0).strength(1, 0.05).life(3);
            }
        } else if (h == Hues.LEY && !own) {
            Motes.light(Cell.ARC, around(at, 0.5 * k)).with(who).size(0.35 * k, 0.3 * k).tint(h.core(), h.ember()).roll(angle(), 0).strength(0.8, 0.1).life(3);
        }
        Arcana.gather(o, at, h, k, done, own);
        if (h != Hues.FIRE && h != Hues.FROST) {
            if (who.tickCount % 6 == 0) {
                double g = who.getY() + 0.03;
                Motes.light(Cell.SIGNS, new Vec3(who.getX(), g, who.getZ())).with(who).flat().size(1.05 * k, 1.15 * k).tint(h.body(), h.ember())
                        .roll(who.tickCount * 0.02, 0.02).strength(0.5, 0.5).life(12);
            }
        }
    }

    private static void show(Minecraft client, SpellFx fx) {
        if (client.level == null || client.level != level) {
            return;
        }
        Hues h = Hues.of(fx.spell());
        Entity who = level.getEntity(fx.entity());
        Vec3 at = fx.at();
        double near = client.player == null ? 99 : client.player.position().distanceTo(at);
        switch (fx.kind()) {
            case RELEASE -> release(client, who, h, at);
            case IMPACT -> {
                if (h == Hues.FROST) {
                    shatter(at, fx.size());
                } else {
                    explode(h, at, fx.size());
                }
                Feel.shake((float) (2.2 * fx.size() / Math.max(2, near)));
            }
            case HEAL -> heal(who, at, fx.size());
            case WAVE -> {
                wave(h, at, fx.size());
                Feel.shake((float) (7 / Math.max(3, near)));
            }
            case TOLL -> {
                toll(at, fx.size());
                Feel.shake((float) (fx.size() * 3 / Math.max(6, near)));
            }
            case WAKE -> awake(h, at, fx.size());
            case WARD -> wardBlow(h, at, fx.size());
            case SEAL -> {
                seal(at);
                Feel.shake(2.5F);
            }
            case FADE -> fade(who, at, fx.size());
            case SHARD -> {
                shard(at, fx.size());
                Feel.shake(fx.size() * 2);
            }
            case RISE -> rise(h, at, fx.size());
            case OMEN -> omen(h, at, fx.size());
            case ERUPT -> {
                erupt(h, at, fx.size());
                Feel.shake((float) (2.4 * fx.size() / Math.max(2.5, near)));
            }
            case RIFT -> rift(h, at, fx.size());
            case BEACON -> beacon(h, at, fx.size() > 1);
            case OATH -> {
                if (fx.spell().startsWith("rite_")) {
                    invocation(h, at);
                    return;
                }
                oath(who, at);
                if (fx.spell().equals("crown")) {
                    crowning(who, at);
                } else if (fx.spell().equals("wedding")) {
                    petals(at);
                }
            }
            default -> Arcana.show(level, fx);
        }
    }

    private static void release(Minecraft client, Entity who, Hues h, Vec3 at) {
        boolean own = who == client.player && client.options.getCameraType().isFirstPerson();
        double k = own ? 0.3 : 1;
        Vec3 look = who == null ? new Vec3(0, 1, 0) : who.getLookAngle();
        if (h == Hues.LIGHT) {
            return;
        }
        Motes.light(Cell.GLOW, at).size(0.6 * k, 1.1 * k).tint(h.body(), h.ember()).strength(0.55, 0.05).life(6);
        if (h == Hues.FROST) {
            Motes.cloud(at.add(look.scale(0.4))).fly(look.scale(0.12)).drag(0.85).size(0.3 * k, 0.9 * k).ease(2).roll(angle(), 0.01).tint(0xE6F6FF, 0xC4E4FF).strength(0.5, 0.05).life(16);
        } else if (h.isHot()) {
            Motes.fire(Film.BURST, at.add(look.scale(0.45))).fly(look.scale(0.16)).drag(0.84).size(0.4 * k, 0.75 * k).ease(2).roll(angle(), 0.02).tint(h.body(), h.body())
                    .play(0.92, 0.08).strength(own ? 0.75 : 0.95, 0.03).life(13);
        }
        Motes.light(Cell.RING, at).size(0.1, 0.8 * k).ease(2.4).tint(h.core(), h.body()).strength(0.6, 0.1).life(8);
        for (int i = Motes.share(16); i > 0; i--) {
            Vec3 v = look.scale(0.25 + 0.3 * r().nextDouble()).add(ball(0.12));
            Motes.light(Cell.EMBER, at).fly(v).drag(0.82).size(0.05 * k, 0.01).streak(0.8).tint(h.core(), h.ember()).strength(1, 0.05).life(6 + r().nextInt(8));
        }
        if (own) {
            Feel.shake(0.7F);
        }
    }

    // ---- in flight

    private static void wake(SpellBolt b) {
        if (b.spell().isEmpty()) {
            return;
        }
        Hues h = Hues.of(b.spell());
        Vec3 v = b.position().subtract(b.xo, b.yo, b.zo);
        Vec3 back = v.scale(-1);
        int steps = Math.max(2, (int) (v.length() / 0.4));
        for (int i = 0; i < steps; i++) {
            Vec3 at = b.position().add(back.scale(i / (double) steps));
            if (h == Hues.FROST) {
                Motes.light(Cell.GLOW, at).size(0.2, 0.02).tint(h.body(), h.ember()).strength(0.6, 0.02).life(9);
                if (r().nextInt(2) == 0) {
                    Motes.light(Cell.FLAKE, around(at, 0.14)).fly(ball(0.015)).lift(-0.0025).size(0.08, 0.02).roll(angle(), 0.1).tint(h.core(), h.body())
                            .strength(0.9, 0.1).life(14 + r().nextInt(16));
                }
                if (i % 2 == 0) {
                    Motes.cloud(at).fly(ball(0.008)).size(0.2, 0.62).roll(angle(), 0.015).tint(0xE6F6FF, 0xC4E4FF).strength(0.42, 0.05).life(20);
                }
            } else {
                double size = 0.26 + 0.1 * r().nextDouble();
                Motes.fire(Film.BURST, around(at, 0.05)).fly(ball(0.012)).lift(0.002).size(size, size * 1.7).roll(angle(), 0.05).tint(h.body(), h.body())
                        .play(0.86, 0.14).strength(0.92, 0.02).life(11 + r().nextInt(6));
                if (r().nextInt(2) == 0) {
                    Motes.light(Cell.EMBER, at).fly(ball(0.05).add(v.scale(0.2))).lift(-0.004).drag(0.96).size(0.035, 0.01).streak(0.5).tint(h.core(), h.ember()).strength(1, 0.02)
                            .life(14 + r().nextInt(18));
                }
            }
        }
        double g = ground(b.position());
        if (b.getY() - g < 3) {
            Motes.light(Cell.GLOW, new Vec3(b.getX(), g, b.getZ())).flat().size(1.5, 1.2).tint(h.body(), h.ember()).strength(0.3 * (1 - (b.getY() - g) / 3), 0.1).life(4);
        }
    }

    // ---- where it lands

    static void explode(Hues h, Vec3 at, double size) {
        double g = ground(at);
        double k = Math.clamp(size, 0.6, 3);
        // One bright moment, then it is the fire that is seen and not the light.
        Motes.light(Cell.STAR, at).size(1.5 * k, 0.3).tint(0xFFFFFF, h.body()).roll(angle(), 0.05).strength(1, 0.02).life(4);
        Motes.light(Cell.GLOW, at).size(1.6 * k, 2.4 * k).tint(h.body(), h.ember()).strength(0.55, 0.02).life(8);
        Motes.light(Cell.RING, at).size(0.3, 2 * k).ease(3).tint(h.core(), h.ember()).strength(0.4, 0.02).life(8);
        Motes.fire(Film.BURST, at).size(1.05 * k, 1.75 * k).ease(2.2).roll(angle(), 0.012).lift(0.0015).tint(h.body(), h.body()).strength(1, 0.01).life(24);
        for (int i = Motes.share(6 * Math.min(k, 1.6)); i > 0; i--) {
            Vec3 d = ball(1);
            Vec3 out = new Vec3(d.x, Math.abs(d.y) * 0.7, d.z);
            double s = (0.45 + 0.4 * r().nextDouble()) * k;
            Motes.fire(Film.BURST, at.add(out.scale(0.35 * k))).fly(out.scale(0.075 * k)).drag(0.88).after(r().nextInt(4)).size(s * 0.7, s * 1.35).ease(2).roll(angle(), 0.02)
                    .tint(h.body(), h.body()).strength(1, 0.02).life(18 + r().nextInt(12));
        }
        if (at.y - g < 1.6) {
            Vec3 floor = new Vec3(at.x, g, at.z);
            Motes.light(Cell.SURGE, floor).flat().size(0.2, 2.1 * k).ease(2.6).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.55, 0.02).life(10);
            Motes.light(Cell.GLOW, floor).flat().size(1.7 * k, 1.3 * k).tint(h.body(), h.ember()).strength(0.45, 0.02).life(30);
            // What was burnt stays black for a while, and small flames linger on it.
            Motes.mist(Cell.CLOUD, floor.add(0, 0.004, 0)).flat().size(1.1 * k, 1.15 * k).roll(angle(), 0).tint(0x14100E, 0x1C1816).strength(0.8, 0.03).life(120);
            for (int i = Motes.share(5 * k); i > 0; i--) {
                double a = angle();
                double d = (0.25 + 0.75 * r().nextDouble()) * k;
                double tall = 0.16 + 0.2 * r().nextDouble();
                Vec3 p = floor.add(Math.cos(a) * d, tall * 0.62, Math.sin(a) * d);
                if (Math.abs(ground(p.add(0, 0.3, 0)) - g) < 0.2) {
                    Motes.fire(Film.FLAME, p).upright(1).size(tall, tall * 0.45).tint(h.body(), h.ember()).play(3.2, r().nextDouble()).after(3).strength(0.95, 0.08).life(34 + r().nextInt(34));
                }
            }
        }
        for (int i = Motes.share(34 * k); i > 0; i--) {
            Vec3 v = ball(0.12 + 0.3 * r().nextDouble()).add(0, 0.12, 0);
            Motes.light(Cell.EMBER, at).fly(v).drag(0.93).lift(-0.018).floor(g).size(0.04, 0.01).streak(0.8).tint(h.core(), h.ember()).strength(1, 0.02)
                    .life(16 + r().nextInt(28));
        }
        for (int i = Motes.share(5 * k); i > 0; i--) {
            Motes.cloud(around(at, 0.4 * k)).fly(ball(0.02).add(0, 0.03, 0)).drag(0.95).lift(0.0012).after(6 + r().nextInt(6)).size(0.6 * k, 1.5 * k).ease(1.8).roll(angle(), 0.01)
                    .tint(0x3E3632, 0x6E6864).strength(0.5, 0.2).life(36 + r().nextInt(22));
        }
        for (int i = Motes.share(9); i > 0; i--) {
            Motes.light(Cell.EMBER, around(at, 0.7 * k)).fly(ball(0.01)).lift(0.0012).shake(0.004).drag(0.96).after(6).size(0.026, 0.01).tint(h.body(), h.ember())
                    .strength(0.9, 0.2).life(40 + r().nextInt(40));
        }
    }

    private static void shatter(Vec3 at, double size) {
        Hues h = Hues.FROST;
        double g = ground(at);
        double k = Math.clamp(size, 1.1, 2);
        Motes.light(Cell.GLOW, at).size(1.1 * k, 1.7 * k).tint(h.body(), h.ember()).strength(0.6, 0.02).life(8);
        crown(at, k, g);
        Motes.light(Cell.STAR, at).size(1.4 * k, 0.3).tint(0xFFFFFF, h.body()).roll(0.3, 0).strength(1, 0.02).life(6);
        Motes.light(Cell.RING, at).size(0.1, 1.3 * k).ease(3).tint(h.core(), h.ember()).strength(0.7, 0.02).life(9);
        if (at.y - g < 1.8) {
            Motes.light(Cell.FLAKE, new Vec3(at.x, g, at.z)).flat().size(0.4, 1.5 * k).ease(3).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.55, 0.05).life(60);
            Motes.light(Cell.GLOW, new Vec3(at.x, g, at.z)).flat().size(1.6 * k, 1.4 * k).tint(h.body(), h.ember()).strength(0.4, 0.02).life(40);
        }
        for (int i = Motes.share(24 * k); i > 0; i--) {
            Vec3 v = ball(0.12 + 0.24 * r().nextDouble()).add(0, 0.1, 0);
            Motes.light(Cell.SHARD, at).fly(v).drag(0.9).lift(-0.024).floor(g).size(0.1 + 0.12 * r().nextDouble(), 0.05).roll(angle(), (r().nextFloat() - 0.5) * 0.7)
                    .tint(h.core(), h.body()).strength(1, 0.02).life(18 + r().nextInt(24));
        }
        for (int i = Motes.share(26 * k); i > 0; i--) {
            Motes.light(Cell.FLAKE, around(at, 0.5 * k)).fly(ball(0.05)).drag(0.92).lift(-0.0018).shake(0.003).size(0.1, 0.03).roll(angle(), 0.06)
                    .tint(h.core(), h.body()).strength(0.9, 0.1).life(24 + r().nextInt(34));
        }
        for (int i = Motes.share(8 * k); i > 0; i--) {
            Motes.cloud(around(at, 0.3 * k)).fly(ball(0.05)).drag(0.92).lift(-0.0008).size(0.4 * k, 1.2 * k).ease(2).roll(angle(), 0.015)
                    .tint(0xEAF7FF, 0xC9E6FA).strength(0.5, 0.05).life(22 + r().nextInt(18));
        }
    }

    /** Ice grows where the lance struck: a ring of spikes from the ground, leaning outwards. */
    private static void crown(Vec3 at, double k, double g) {
        if (at.y - g > 2) {
            return;
        }
        int n = Motes.share(11);
        for (int i = 0; i < n; i++) {
            double a = i * Math.TAU / Math.max(1, n) + r().nextDouble() * 0.3;
            double d = (0.45 + 0.35 * r().nextDouble()) * k;
            double tall = (0.6 + 0.7 * r().nextDouble()) * k;
            double lean = (r().nextDouble() - 0.5) * 0.7;
            int after = r().nextInt(3);
            int life = 50 + r().nextInt(24);
            Vec3 p = new Vec3(at.x + Math.cos(a) * d, g + tall * 0.42, at.z + Math.sin(a) * d);
            // The ice itself, which can be seen by day as well, and the light in it.
            Motes.mist(Cell.SHARD, p).size(tall * 0.14, tall * 0.66).ease(9).roll(lean, 0).tint(0xD8F1FF, 0x8FC4E8).after(after).strength(0.95, 0.03).life(life);
            Motes.light(Cell.SHARD, p).size(tall * 0.12, tall * 0.62).ease(9).roll(lean, 0).tint(Hues.FROST.core(), Hues.FROST.body()).after(after).strength(0.55, 0.04).life(life);
        }
        // Cold air creeps outwards along the ground.
        for (int i = Motes.share(9); i > 0; i--) {
            double a = angle();
            Motes.cloud(new Vec3(at.x + Math.cos(a) * 0.5 * k, g + 0.16, at.z + Math.sin(a) * 0.5 * k)).fly(Math.cos(a) * 0.07, 0, Math.sin(a) * 0.07).drag(0.94).after(r().nextInt(8))
                    .size(0.35 * k, 0.95 * k).ease(1.6).roll(angle(), 0.008).tint(0xEAF7FF, 0xBFDDF2).strength(0.5, 0.1).life(44 + r().nextInt(26));
        }
    }

    /**
     * An oath is sworn. Candle flames spring up round whoever kneels, one after the other; the blade touches; then the hall answers, shafts of light
     * stand round the circle, and gold dust sinks from the rafters until the bell has died away.
     */
    private static void oath(Entity who, Vec3 at) {
        Hues h = Hues.LIGHT;
        boolean own = who == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        double g = Math.max(at.y - 1, ground(at.add(0, 0.3, 0)));
        Vec3 floor = new Vec3(at.x, g + 0.03, at.z);
        Motes.light(Cell.GLOW, floor).flat().size(1.4, 4.2).ease(2).tint(h.body(), h.ember()).strength(0.5, 0.3).life(150);
        candles(floor, g);
        // Dust drawn in from all sides while the bell still rings alone.
        for (int i = Motes.share(80); i > 0; i--) {
            double a = angle();
            double d = 2.8 + 2.8 * r().nextDouble();
            Vec3 p = floor.add(Math.cos(a) * d, 0.1 + 1.6 * r().nextDouble(), Math.sin(a) * d);
            Motes.light(i % 4 == 0 ? Cell.STAR : Cell.MOTE, p).fly(-Math.cos(a) * d * 0.045 - Math.sin(a) * 0.04, 0.02, -Math.sin(a) * d * 0.045 + Math.cos(a) * 0.04).drag(0.96)
                    .after(r().nextInt(30)).size(i % 4 == 0 ? 0.12 : 0.06, 0.02).roll(angle(), 0.05).tint(h.core(), h.body()).strength(0.95, 0.15).life(26 + r().nextInt(18));
        }
        // The blade.
        Motes.light(Cell.RING, floor).flat().after(Vow.BLADE).size(0.3, 2.6).ease(2.6).tint(h.core(), h.ember()).strength(0.6, 0.02).life(24);
        if (!own) {
            Motes.light(Cell.STAR, at.add(0, 1.15, 0)).after(Vow.BLADE).size(0.9, 0.1).roll(0.4, 0).tint(0xFFFFFF, h.body()).strength(1, 0.05).life(10);
        }
        answer(floor, own);
        Entity lord = TalkScreen.partner(Minecraft.getInstance());
        if (lord != null) {
            halo(lord, at);
        }
        // Gold dust sinks through the light.
        for (int i = Motes.share(300); i > 0; i--) {
            double a = angle();
            double d = 0.9 + 3.4 * Math.sqrt(r().nextDouble());
            boolean star = i % 6 == 0;
            Motes.light(star ? Cell.STAR : Cell.MOTE, floor.add(Math.cos(a) * d, 2.2 + 1.6 * r().nextDouble(), Math.sin(a) * d)).fly(0, -0.022 - 0.014 * r().nextDouble(), 0).shake(0.0025)
                    .drag(0.995).floor(g).after(Vow.ANSWER + 2 + r().nextInt(56)).size(star ? 0.1 : 0.06, star ? 0.03 : 0.03).roll(angle(), 0.04).tint(h.core(), h.ember())
                    .strength(0.95, 0.2).life(56 + r().nextInt(46));
        }
    }

    /** Points of light gather over the head, sink on to it as a ring, and burst into a crown of rays. */
    private static void crowning(Entity who, Vec3 at) {
        Hues h = Hues.LIGHT;
        double brow = who == null ? at.y + 1.9 : who.getEyeY() + 0.34;
        boolean own = who == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        // From inside it stands before the eyes instead of around them.
        double wide = own ? 1.5 : 0.36;
        int n = 24;
        for (int i = 0; i < n; i++) {
            double a = i * Math.TAU / n;
            Vec3 on = new Vec3(at.x + Math.cos(a) * wide, brow + 1.1, at.z + Math.sin(a) * wide);
            Motes.light(i % 4 == 0 ? Cell.STAR : Cell.MOTE, on).fly(0, -1.1 / Vow.BLADE, 0).size(i % 4 == 0 ? 0.16 : 0.07, 0.07).roll(a, 0.03).tint(h.core(), h.body()).strength(0.2, 1).life(Vow.BLADE);
            Vec3 rest = new Vec3(on.x, brow, on.z);
            Motes.light(i % 4 == 0 ? Cell.STAR : Cell.MOTE, rest).after(Vow.BLADE).size(i % 4 == 0 ? 0.13 : 0.06, 0.05).roll(a, 0.02).tint(h.core(), h.body()).strength(1, 0.5).life(Vow.ANSWER - Vow.BLADE + 40);
            if (i % 4 == 0) {
                Motes.light(Cell.GLOW, rest.add(0, 0.5, 0)).upright(6).after(Vow.ANSWER).size(0.06, 0.22).ease(2).tint(h.core(), h.ember()).strength(0.7, 0.05).life(60);
            }
            for (int k = Motes.share(4); k > 0; k--) {
                Motes.light(Cell.EMBER, rest).fly(Math.cos(a) * 0.1 * r().nextDouble(), 0.08 + 0.1 * r().nextDouble(), Math.sin(a) * 0.1 * r().nextDouble()).drag(0.95).lift(-0.004)
                        .after(Vow.ANSWER + r().nextInt(6)).size(0.05, 0.01).tint(h.core(), h.ember()).strength(1, 0.05).life(34 + r().nextInt(26));
            }
        }
    }

    /**
     * A mage tower at work, as one sees it across the valley: a shaft of light out of its crystal, and while the ritual is still being held also rings that
     * climb it, signs that turn over the roof and light that is drawn in from the hills. Shown anew every two seconds.
     */
    private static void beacon(Hues h, Vec3 at, boolean held) {
        double k = held ? 1 : 0.45;
        Motes.light(Cell.GLOW, at).size(held ? 8 : 5, held ? 10 : 6.5).tint(h.body(), h.ember()).strength(0.6 * k, 0.4).life(56);
        Motes.light(Cell.GLOW, at.add(0, 38, 0)).upright(26).size(held ? 2.6 : 1.5, held ? 3 : 1.7).tint(h.body(), h.ember()).strength(0.7 * k, 0.4).life(58);
        Motes.light(Cell.GLOW, at.add(0, 32, 0)).upright(60).size(held ? 0.9 : 0.5, held ? 1.1 : 0.6).tint(h.core(), h.body()).strength(0.95 * k, 0.4).life(58);
        for (int i = Motes.share(held ? 46 : 14); i > 0; i--) {
            double a = angle();
            double d = 0.6 + 1.6 * r().nextDouble();
            Motes.light(i % 3 == 0 ? Cell.STAR : Cell.MOTE, at.add(Math.cos(a) * d, 2 + 10 * r().nextDouble(), Math.sin(a) * d)).fly(-Math.sin(a) * 0.05, 0.16 + 0.2 * r().nextDouble(), Math.cos(a) * 0.05)
                    .after(r().nextInt(40)).size(i % 3 == 0 ? 0.4 : 0.16, 0.05).roll(angle(), 0.05).tint(h.core(), h.body()).strength(0.95, 0.2).life(40 + r().nextInt(30));
        }
        if (!held) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            Motes.light(Cell.RING, at.add(0, 2, 0)).flat().fly(0, 0.55, 0).after(i * 10).size(1.4, 5.5).ease(1.6).tint(h.core(), h.ember()).strength(0.7, 0.02).life(48);
        }
        Motes.light(Cell.SIGNS, at.add(0, 16, 0)).flat().size(12, 12.8).roll(level.getGameTime() * 0.012, 0.012).tint(h.core(), h.body()).strength(0.85, 0.5).life(54);
        Motes.light(Cell.SIGNS, at.add(0, 22, 0)).flat().size(7, 7.5).roll(-level.getGameTime() * 0.02, -0.02).tint(h.core(), h.body()).strength(0.85, 0.5).life(54);
        for (int i = Motes.share(30); i > 0; i--) {
            double a = angle();
            Vec3 from = at.add(Math.cos(a) * 24, -8 + 20 * r().nextDouble(), Math.sin(a) * 24);
            Motes.light(Cell.WISP, from).pull(at, 0.012, 0.1).drag(0.97).after(r().nextInt(40)).size(0.6, 0.2).roll(angle(), 0.05).tint(h.core(), h.body()).strength(0.7, 0.3).life(60);
        }
    }

    /** Whoever orders a ritual stands for a moment in a circle of signs. */
    private static void invocation(Hues h, Vec3 at) {
        Vec3 floor = new Vec3(at.x, Math.max(at.y - 1, ground(at.add(0, 0.3, 0))) + 0.03, at.z);
        Motes.light(Cell.GLOW, floor).flat().size(1, 4.4).ease(2).tint(h.body(), h.ember()).strength(0.6, 0.1).life(80);
        Motes.light(Cell.SIGNS, floor.add(0, 0.02, 0)).flat().size(0.6, 3.4).ease(2.4).roll(0, 0.02).tint(h.core(), h.ember()).strength(0.9, 0.1).life(90);
        Motes.light(Cell.SIGNS, floor.add(0, 0.04, 0)).flat().after(8).size(0.4, 2).ease(2.4).roll(1, -0.03).tint(h.core(), h.body()).strength(0.8, 0.1).life(80);
        for (int i = 0; i < 3; i++) {
            Motes.light(Cell.RING, floor).flat().after(12 + i * 10).size(0.4, 5.5).ease(2.2).tint(h.core(), h.ember()).strength(0.6 - 0.12 * i, 0.02).life(36);
        }
        for (int i = Motes.share(130); i > 0; i--) {
            double a = angle();
            double d = 1.6 + 1.6 * r().nextDouble();
            boolean sign = i % 5 == 0;
            Motes.light(sign ? Cell.STAR : Cell.MOTE, floor.add(Math.cos(a) * d, 0.1, Math.sin(a) * d)).fly(-Math.sin(a) * 0.03, 0.03 + 0.05 * r().nextDouble(), Math.cos(a) * 0.03).drag(0.985)
                    .after(r().nextInt(50)).size(sign ? 0.14 : 0.05, 0.02).roll(angle(), 0.05).tint(h.core(), h.body()).strength(0.95, 0.15).life(36 + r().nextInt(30));
        }
    }

    /** Petals come down over a wedding. */
    private static void petals(Vec3 at) {
        double g = ground(at.add(0, 0.3, 0));
        for (int i = Motes.share(260); i > 0; i--) {
            double a = angle();
            double d = 0.4 + 3.6 * Math.sqrt(r().nextDouble());
            int colour = i % 3 == 0 ? 0xFFF6EE : i % 3 == 1 ? 0xF2B8B0 : 0xE08C94;
            Motes.cloud(new Vec3(at.x + Math.cos(a) * d, g + 2.6 + 1.6 * r().nextDouble(), at.z + Math.sin(a) * d)).fly(ball(0.012).add(0, -0.03, 0)).shake(0.006).drag(0.99).floor(g + 0.03)
                    .after(Vow.BLADE + r().nextInt(90)).size(0.05 + 0.03 * r().nextDouble(), 0.05).roll(angle(), 0.12).tint(colour, colour).strength(1, 0.7).life(90 + r().nextInt(60));
        }
    }

    private static final Cell[] TONGUES = {Cell.FLAME_1, Cell.FLAME_2, Cell.FLAME_3};

    /** A circle of small flames, lit one after the other. */
    private static void candles(Vec3 floor, double g) {
        Hues h = Hues.FIRE;
        double turn = angle();
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = turn + i * Math.TAU / n;
            double tall = 0.15 + 0.05 * r().nextDouble();
            Vec3 foot = floor.add(Math.cos(a) * 2.15, 0, Math.sin(a) * 2.15);
            // On the floor, or on a table if there is one.
            double on = ground(foot.add(0, 1.4, 0));
            if (on > g + 1.3 || on < g - 0.6) {
                continue;
            }
            foot = new Vec3(foot.x, on, foot.z);
            int lit = 2 + i * (Vow.BLADE - 4) / n;
            int out = Vow.LENGTH - 14 + r().nextInt(16);
            for (int t = lit; t < out; t += 4) {
                // It flickers, leaps when the hall answers, and burns down at the end.
                double leap = Math.max(0, 1 - Math.abs(t - Vow.ANSWER - 5) / 14.0);
                double s = tall * Math.min(1, (out - t) / 20.0 + 0.3) * (0.92 + 0.16 * r().nextDouble()) * (1 + 1.1 * leap);
                Cell tongue = TONGUES[r().nextInt(TONGUES.length)];
                Motes.light(tongue, foot.add(0, s * 0.94, 0)).upright(1).after(t).size(s, s).tint(h.body(), h.body()).strength(0.85, 0.5).life(8);
                Motes.light(tongue, foot.add(0, s * 0.62, 0)).upright(1).after(t).size(s * 0.6, s * 0.6).tint(0xFFF4CC, h.core()).strength(0.95, 0.5).life(8);
            }
            Motes.light(Cell.GLOW, foot.add(0, tall, 0)).after(lit).size(0.5, 0.4).tint(h.body(), h.ember()).strength(0.42, 0.06).life(out - lit);
            Motes.light(Cell.GLOW, foot.add(0, 0.02, 0)).flat().after(lit).size(0.7, 0.6).tint(h.body(), h.ember()).strength(0.5, 0.06).life(out - lit);
            for (int k = Motes.share(3); k > 0; k--) {
                Motes.light(Cell.EMBER, foot.add(0, 0.2, 0)).fly(ball(0.012).add(0, 0.045, 0)).drag(0.97).shake(0.003).after(Vow.ANSWER + r().nextInt(8)).size(0.028, 0.008).tint(h.core(), h.ember())
                        .strength(1, 0.05).life(26 + r().nextInt(24));
            }
        }
    }

    /** The hall answers: waves over the floor, shafts of light round the circle, and sparks that rise between them. */
    private static void answer(Vec3 floor, boolean own) {
        Hues h = Hues.LIGHT;
        Motes.light(Cell.SURGE, floor).flat().after(Vow.ANSWER).size(0.4, 4.4).ease(2.6).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.75, 0.04).life(26);
        Motes.light(Cell.GLOW, floor).flat().after(Vow.ANSWER).size(3.2, 4.6).tint(h.core(), h.ember()).strength(0.55, 0.08).life(70);
        for (int i = 0; i < 3; i++) {
            Motes.light(Cell.RING, floor).flat().after(Vow.ANSWER + i * 9).size(0.4, 5.5 + i).ease(2.2).tint(h.core(), h.ember()).strength(0.6 - 0.12 * i, 0.02).life(40);
        }
        double turn = angle();
        int n = 16;
        for (int i = 0; i < n; i++) {
            double a = turn + i * Math.TAU / n + 0.2 * r().nextDouble();
            double d = 1.9 + 1.5 * r().nextDouble();
            double wide = 0.16 + 0.16 * r().nextDouble();
            Motes.light(Cell.GLOW, floor.add(Math.cos(a) * d, 1.5, Math.sin(a) * d)).upright(11 + 5 * r().nextDouble()).after(Vow.ANSWER + r().nextInt(7)).size(wide * 0.6, wide * 1.5)
                    .tint(h.core(), h.ember()).strength(own ? 0.6 : 0.5, 0.18).life(66 + r().nextInt(26));
        }
        for (int i = Motes.share(7); i > 0; i--) {
            double a = angle();
            double d = 2.2 + 1.8 * r().nextDouble();
            Motes.cloud(floor.add(Math.cos(a) * d, 0.3, Math.sin(a) * d)).fly(-Math.sin(a) * 0.012, 0.004, Math.cos(a) * 0.012).drag(0.98).after(Vow.ANSWER - 10 + r().nextInt(16)).size(0.5, 1.3)
                    .ease(1.6).roll(angle(), 0.006).tint(0xFFE9B8, 0xE8C688).strength(0.16, 0.35).life(70 + r().nextInt(30));
        }
        for (int i = Motes.share(90); i > 0; i--) {
            double a = angle();
            double d = (own ? 1.1 : 0.4) + 1.7 * r().nextDouble();
            boolean star = i % 5 == 0;
            Motes.light(star ? Cell.STAR : Cell.MOTE, floor.add(Math.cos(a) * d, 0.1, Math.sin(a) * d)).fly(-Math.sin(a) * 0.03, 0.08 + 0.13 * r().nextDouble(), Math.cos(a) * 0.03)
                    .drag(0.965).lift(-0.0012).after(Vow.ANSWER + r().nextInt(26)).size(star ? 0.12 : 0.06, 0.012).roll(angle(), 0.05).tint(h.core(), h.ember()).strength(1, 0.05)
                    .life(40 + r().nextInt(34));
        }
    }

    /** Whoever takes the oath stands before the light for a moment. */
    private static void halo(Entity lord, Vec3 from) {
        Hues h = Hues.LIGHT;
        Vec3 away = lord.position().subtract(from).multiply(1, 0, 1).normalize();
        Vec3 head = lord.getEyePosition().add(away.scale(0.2));
        Motes.light(Cell.GLOW, head).upright(1).after(Vow.ANSWER - 6).size(1.1, 1.9).ease(2).tint(h.body(), h.ember()).strength(0.6, 0.15).life(84);
        for (int i = 0; i < 2; i++) {
            Motes.light(Cell.SURGE, head).upright(1).after(Vow.ANSWER - 2 + i * 7).size(0.5, 1.5 + 0.5 * i).ease(2.2).tint(h.core(), h.ember()).strength(0.5 - 0.15 * i, 0.08).life(48);
        }
    }

    private static void heal(Entity who, Vec3 at, double size) {
        Hues h = Hues.LIGHT;
        double tall = who == null ? 1.8 : who.getBbHeight();
        double k = Math.clamp(size, 0.6, 2);
        boolean own = who == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        Vec3 floor = at.add(0, 0.04, 0);
        Motes.light(Cell.SIGNS, floor).with(who).flat().size(0.3, 1.5 * k).ease(3).roll(angle(), 0.03).tint(h.core(), h.ember()).strength(0.85, 0.1).life(34);
        Motes.light(Cell.SURGE, floor).with(who).flat().size(0.2, 2.1 * k).ease(2.4).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.55, 0.05).life(16);
        Motes.light(Cell.GLOW, floor).with(who).flat().size(1.6 * k, 2 * k).tint(h.body(), h.ember()).strength(0.55, 0.15).life(30);
        if (!own) {
            Motes.light(Cell.GLOW, at.add(0, tall * 0.55, 0)).with(who).size(1.1 * k, 1.5 * k).tint(h.core(), h.ember()).strength(0.6, 0.2).life(22);
        }
        for (int i = Motes.share(36 * k); i > 0; i--) {
            double a = angle();
            double d = (own ? 0.75 : 0.45) + 0.35 * r().nextDouble();
            Vec3 p = at.add(Math.cos(a) * d, r().nextDouble() * 0.5, Math.sin(a) * d);
            Motes.light(i % 3 == 0 ? Cell.STAR : Cell.MOTE, p).with(who).fly(-Math.sin(a) * 0.05, 0.05 + 0.05 * r().nextDouble(), Math.cos(a) * 0.05)
                    .drag(0.97).after(r().nextInt(12)).size(i % 3 == 0 ? 0.12 : 0.07, 0.01).roll(angle(), 0.05).tint(h.core(), h.body()).strength(0.95, 0.15)
                    .life(18 + r().nextInt(18));
        }
        for (int i = 0; i < 7; i++) {
            // Shafts of light rise out of the circle.
            double a = i * Math.TAU / 7 + 0.3;
            double wide = 0.1 + 0.08 * r().nextDouble();
            Motes.light(Cell.GLOW, at.add(Math.cos(a) * 0.95 * k, 0.9, Math.sin(a) * 0.95 * k)).with(who).upright(8 + 5 * r().nextDouble()).fly(0, 0.012, 0).after(i % 4 * 2)
                    .size(wide, wide * 0.6).tint(h.core(), h.ember()).strength(own ? 0.3 : 0.55, 0.25).life(24 + r().nextInt(12));
        }
        for (int i = Motes.share(8 * k); i > 0; i--) {
            double a = angle();
            Motes.light(Cell.WISP, at.add(Math.cos(a) * 0.6, 0.2 + r().nextDouble() * tall * 0.7, Math.sin(a) * 0.6)).with(who)
                    .fly(-Math.sin(a) * 0.07, 0.04, Math.cos(a) * 0.07).after(r().nextInt(8)).size(0.32, 0.5).tint(h.body(), h.ember()).strength(0.6, 0.3).life(16);
        }
    }

    // ---- the bell and its servants

    /** Blocks per tick at which the ring runs outwards, as the server has it. */
    private static final double PACE = 0.5;
    private static final double START = 1.2;

    private static void wave(Hues h, Vec3 at, double reach) {
        int life = (int) ((reach - START) / PACE);
        Vec3 floor = at.add(0, 0.12, 0);
        Motes.light(Cell.SURGE, floor).flat().size(START / 0.92, reach / 0.92).tint(h.core(), h.body()).roll(angle(), 0.004).strength(1, 0.02).life(life);
        Motes.light(Cell.SURGE, floor.add(0, 0.25, 0)).flat().size(START / 0.92, reach / 0.92).tint(h.body(), h.ember()).roll(angle(), -0.004).strength(0.6, 0.02).life(life);
        Motes.light(Cell.GLOW, at.add(0, 1, 0)).size(2, 3.4).tint(h.body(), h.ember()).strength(0.6, 0.02).life(10);
        // A crest of light and spray that can be seen from the side, and so be jumped.
        int n = Motes.share(110);
        for (int i = 0; i < n; i++) {
            double a = i * Math.TAU / n + r().nextDouble() * 0.05;
            double v = PACE * (0.985 + 0.03 * r().nextDouble());
            Cell c = i % 4 == 0 ? Cell.ARC : i % 4 == 1 ? h == Hues.LEY ? Cell.DROP : Cell.EMBER : Cell.GLOW;
            Motes.light(c, floor.add(Math.cos(a) * START, 0.12 + 0.25 * r().nextDouble(), Math.sin(a) * START)).fly(Math.cos(a) * v, 0, Math.sin(a) * v)
                    .upright(1.2).size(0.18, c == Cell.GLOW ? 0.75 : 0.4).tint(h.core(), h.body()).strength(0.75, 0.03).life(life);
        }
        int flames = h.isHot() ? Motes.share(44) : 0;
        for (int i = 0; i < flames; i++) {
            double a = i * Math.TAU / flames;
            Motes.fire(Film.FLAME, floor.add(Math.cos(a) * START, 0.3, Math.sin(a) * START)).fly(Math.cos(a) * PACE, 0, Math.sin(a) * PACE).upright(0.8)
                    .size(0.35, 0.95).tint(h.body(), h.body()).play(life / 14.0, r().nextDouble()).strength(0.8, 0.04).life(life);
        }
        for (int i = Motes.share(26); i > 0; i--) {
            double a = angle();
            double v = 0.1 + 0.2 * r().nextDouble();
            Motes.mist(Cell.CLOUD, floor).fly(Math.cos(a) * v, 0.03, Math.sin(a) * v).drag(0.93).size(0.4, 1.4).roll(angle(), 0.02).tint(0x8FA0AC, 0x5E6C78)
                    .strength(0.4, 0.05).life(26 + r().nextInt(14));
        }
    }

    private static void toll(Vec3 at, double size) {
        Hues h = Hues.LEY;
        for (int i = 0; i < 3; i++) {
            Motes.light(Cell.RING, at).after(i * 5).size(0.5, 5 * size).ease(1.5).tint(h.core(), h.ember()).strength(0.42 - 0.1 * i, 0.04).life(26);
            Motes.light(Cell.SURGE, at.subtract(0, 1.2 + i * 0.4, 0)).after(i * 5).flat().size(0.5, 6 * size).ease(1.4).roll(angle(), 0.005).tint(h.body(), h.ember())
                    .strength(0.5 - 0.1 * i, 0.04).life(30);
        }
        Motes.light(Cell.GLOW, at).size(1.6 * size, 3 * size).tint(h.core(), h.ember()).strength(0.7, 0.03).life(16);
        for (int i = Motes.share(30); i > 0; i--) {
            Motes.light(Cell.MOTE, around(at, 1.5)).fly(ball(0.12)).drag(0.95).lift(-0.001).size(0.09, 0.02).tint(h.core(), h.ember()).strength(0.8, 0.05)
                    .life(30 + r().nextInt(30));
        }
        // Dust is shaken from the vault above.
        for (int i = Motes.share(26); i > 0; i--) {
            Vec3 p = at.add((r().nextDouble() - 0.5) * 16, 2 + r().nextDouble() * 2, (r().nextDouble() - 0.5) * 16);
            Motes.mist(Cell.SMOKE, p).fly(0, -0.03, 0).lift(-0.0015).after(r().nextInt(12)).size(0.15, 0.55).roll(angle(), 0.01).tint(0x9A968E, 0x77736C)
                    .strength(0.3, 0.2).life(50 + r().nextInt(30));
        }
    }

    private static void awake(Hues h, Vec3 at, double size) {
        Motes.light(Cell.GLOW, at).size(0.4 * size, 1.9 * size).ease(2).tint(h.core(), h.ember()).strength(0.95, 0.05).life(18);
        Motes.light(Cell.STAR, at).size(1.2 * size, 0.2).tint(h.core(), h.body()).strength(0.9, 0.05).life(10);
        for (int i = Motes.share(18 * size); i > 0; i--) {
            double a = angle();
            Motes.light(i % 2 == 0 ? Cell.WISP : Cell.MOTE, at.add(Math.cos(a) * 0.3, 0, Math.sin(a) * 0.3)).fly(Math.cos(a) * 0.03, 0.06 + 0.06 * r().nextDouble(), Math.sin(a) * 0.03)
                    .drag(0.95).size(i % 2 == 0 ? 0.25 : 0.08, 0.02).roll(angle(), 0.05).tint(h.core(), h.ember()).strength(0.9, 0.1).life(18 + r().nextInt(18));
        }
    }

    private static void ward(HumanoidNpc n) {
        Hues h = Hues.LEY;
        double k = n.role().size();
        Vec3 mid = n.position().add(0, n.getBbHeight() * 0.5, 0);
        double a = angle();
        double y = r().nextDouble() * n.getBbHeight();
        for (int i = Motes.share(2.5); i > 0; i--) {
            Motes.light(Cell.WISP, n.position().add(Math.cos(a + i) * 0.95 * k, y, Math.sin(a + i) * 0.95 * k)).with(n).fly(-Math.sin(a + i) * 0.06, 0.02, Math.cos(a + i) * 0.06)
                    .size(0.4 * k, 0.5 * k).tint(h.core(), h.ember()).strength(0.55, 0.3).life(14);
        }
        if (n.tickCount % 8 == 0) {
            Motes.light(Cell.RING, mid).with(n).size(1.25 * k, 1.35 * k).tint(h.body(), h.ember()).strength(0.42, 0.5).life(16);
            Motes.light(Cell.SIGNS, n.position().add(0, 0.05, 0)).with(n).flat().size(1.6 * k, 1.6 * k).roll(n.tickCount * 0.03, 0.03).tint(h.core(), h.ember())
                    .strength(0.6, 0.5).life(16);
        }
    }

    private static void wardBlow(Hues h, Vec3 at, double size) {
        boolean broken = size > 1.5;
        Motes.light(Cell.RING, at).size(0.2, 1.3 * size).ease(2.5).tint(h.core(), h.ember()).strength(0.85, 0.04).life(broken ? 16 : 9);
        Motes.light(Cell.GLOW, at).size(0.8 * size, 1.3 * size).tint(h.core(), h.ember()).strength(0.8, 0.04).life(10);
        for (int i = Motes.share(broken ? 50 : 12); i > 0; i--) {
            Vec3 d = ball(1);
            Motes.light(i % 2 == 0 ? Cell.SHARD : Cell.ARC, at.add(d.scale(0.5 * size))).fly(d.scale(broken ? 0.2 : 0.09)).drag(0.92).lift(broken ? -0.01 : 0)
                    .size(broken ? 0.24 : 0.14, 0.04).roll(angle(), 0.2).tint(h.core(), h.body()).strength(0.95, 0.03).life(12 + r().nextInt(broken ? 24 : 8));
        }
        if (broken) {
            Feel.shake(3);
        }
    }

    private static void seal(Vec3 at) {
        Hues h = Hues.LEY;
        Motes.light(Cell.GLOW, at).size(1.5, 4.5).tint(h.core(), h.ember()).strength(0.7, 0.05).life(50);
        for (int i = 0; i < 4; i++) {
            Motes.light(Cell.RING, at).after(i * 7).size(0.6, 5).ease(1.8).tint(h.core(), h.ember()).strength(0.6, 0.05).life(28);
            Motes.light(Cell.SIGNS, at).after(i * 4).size(1.5 + i * 0.5, 2.4 + i * 0.6).roll(i, i % 2 == 0 ? 0.03 : -0.03).tint(h.core(), h.ember()).strength(0.7, 0.15).life(46);
        }
        for (int i = Motes.share(90); i > 0; i--) {
            Vec3 d = ball(1);
            Motes.light(i % 3 == 0 ? Cell.STAR : Cell.MOTE, at.add(d.scale(1.6))).fly(d.scale(0.05 + 0.1 * r().nextDouble())).drag(0.96).after(r().nextInt(22))
                    .size(0.12, 0.02).tint(h.core(), h.ember()).strength(0.95, 0.1).life(24 + r().nextInt(30));
        }
        for (int i = Motes.share(30); i > 0; i--) {
            Motes.mist(Cell.CLOUD, at.add((r().nextDouble() - 0.5) * 4, -1.6 + r().nextDouble(), (r().nextDouble() - 0.5) * 4)).fly(ball(0.04)).drag(0.95)
                    .after(r().nextInt(20)).size(0.5, 1.8).roll(angle(), 0.01).tint(0xA39C90, 0x7C766C).strength(0.45, 0.1).life(50 + r().nextInt(30));
        }
    }

    private static void fade(Entity who, Vec3 at, double size) {
        Hues h = Hues.LEY;
        double tall = who == null ? 2 : who.getBbHeight();
        Motes.light(Cell.GLOW, at.add(0, tall / 2, 0)).size(size, 1.8 * size).tint(h.core(), h.ember()).strength(0.8, 0.2).life(40);
        Motes.light(Cell.SURGE, at.add(0, 0.06, 0)).flat().size(0.3, 3 * size).ease(2).tint(h.core(), h.ember()).strength(0.8, 0.04).life(30);
        for (int i = Motes.share(70 * Math.min(2, size)); i > 0; i--) {
            Vec3 p = at.add((r().nextDouble() - 0.5) * size, r().nextDouble() * tall, (r().nextDouble() - 0.5) * size);
            Cell c = i % 3 == 0 ? Cell.WISP : i % 3 == 1 ? Cell.MOTE : Cell.DROP;
            Motes.light(c, p).fly(ball(0.02).add(0, 0.03 + 0.05 * r().nextDouble(), 0)).shake(0.004).drag(0.97).after(r().nextInt(26)).size(c == Cell.WISP ? 0.35 : 0.1, 0.02)
                    .roll(c == Cell.DROP ? Math.PI : angle(), c == Cell.DROP ? 0 : 0.04).tint(h.core(), h.ember()).strength(0.9, 0.2).life(30 + r().nextInt(40));
        }
    }

    private static void shard(Vec3 at, double size) {
        toll(at, size * 1.4);
        seal(at);
        for (int i = Motes.share(60 * size); i > 0; i--) {
            Vec3 d = ball(1);
            Motes.light(Cell.SHARD, at).fly(d.scale(0.1 + 0.25 * r().nextDouble())).drag(0.95).lift(-0.006).size(0.22, 0.05).roll(angle(), 0.2)
                    .tint(0xFFFFFF, Hues.LEY.body()).strength(1, 0.02).life(30 + r().nextInt(40));
        }
    }

    private static void rise(Hues h, Vec3 at, double size) {
        if (h != Hues.LEY) {
            unearth(h, at, size);
            return;
        }
        double g = at.y + 0.05;
        Motes.light(Cell.SURGE, new Vec3(at.x, g, at.z)).flat().size(0.2, 1.8 * size).ease(2).tint(0x9FD8F0, 0x1E4A6A).strength(0.7, 0.05).life(26);
        Motes.light(Cell.GLOW, new Vec3(at.x, g, at.z)).flat().size(1.4 * size, 1.8 * size).tint(Hues.LEY.body(), Hues.LEY.ember()).strength(0.6, 0.2).life(40);
        for (int i = Motes.share(34 * size); i > 0; i--) {
            double a = angle();
            double d = 0.6 * r().nextDouble() * size;
            Motes.light(Cell.DROP, at.add(Math.cos(a) * d, 0.1, Math.sin(a) * d)).fly(Math.cos(a) * 0.05, 0.16 + 0.14 * r().nextDouble(), Math.sin(a) * 0.05)
                    .lift(-0.018).floor(g).after(r().nextInt(6)).size(0.07, 0.03).tint(0xBFE6F6, 0x3F7C9C).strength(0.8, 0.05).life(20 + r().nextInt(10));
        }
        for (int i = Motes.share(10); i > 0; i--) {
            Motes.mist(Cell.CLOUD, at.add(ball(0.5))).fly(ball(0.02)).size(0.4, 1.2).roll(angle(), 0.01).tint(0x7F98A4, 0x4A5C68).strength(0.4, 0.15).life(40);
        }
    }

    /** Whoever does not come out of water comes out of the ground: earth, dust and the light of their place. */
    private static void unearth(Hues h, Vec3 at, double size) {
        double g = at.y + 0.05;
        Vec3 floor = new Vec3(at.x, g, at.z);
        Motes.light(Cell.SURGE, floor).flat().size(0.2, 1.8 * size).ease(2).tint(h.core(), h.ember()).strength(0.7, 0.05).life(26);
        Motes.light(Cell.GLOW, floor).flat().size(1.4 * size, 1.8 * size).tint(h.body(), h.ember()).strength(0.6, 0.2).life(40);
        for (int i = Motes.share(26 * size); i > 0; i--) {
            double a = angle();
            double d = 0.6 * r().nextDouble() * size;
            Motes.light(i % 3 == 0 ? Cell.WISP : Cell.EMBER, at.add(Math.cos(a) * d, 0.1, Math.sin(a) * d)).fly(Math.cos(a) * 0.05, 0.12 + 0.16 * r().nextDouble(), Math.sin(a) * 0.05)
                    .drag(0.94).lift(-0.006).after(r().nextInt(6)).size(i % 3 == 0 ? 0.24 : 0.05, 0.02).roll(i % 3 == 0 ? angle() : 0, 0).tint(h.core(), h.ember()).strength(0.9, 0.05)
                    .life(20 + r().nextInt(14));
        }
        for (int i = Motes.share(16 * size); i > 0; i--) {
            double a = angle();
            double v = 0.03 + 0.06 * r().nextDouble();
            Motes.mist(Cell.CLOUD, floor.add(Math.cos(a) * 0.4 * size, 0.1, Math.sin(a) * 0.4 * size)).fly(Math.cos(a) * v, 0.03, Math.sin(a) * v).drag(0.92).size(0.4, 1.3).roll(angle(), 0.012)
                    .tint(0x9A8C78, 0x5A5046).strength(0.5, 0.1).life(34 + r().nextInt(16));
        }
    }

    /** The ground stands open: a wound of light with a rim of dark earth, and what it breathes out goes straight up into the sky. */
    private static void rift(Hues h, Vec3 at, double size) {
        double g = ground(at.add(0, 0.8, 0));
        Vec3 floor = new Vec3(at.x, (g > at.y - 3 ? g : at.y) + 0.04, at.z);
        // It lies the same way each time, or it would look like something that turns.
        double lie = (at.x * 0.7 + at.z * 1.3) % Math.PI;
        for (int i = -4; i <= 4; i++) {
            double bend = 0.35 * Math.sin(i * 1.9 + lie * 5);
            double x = (Math.cos(lie) * i * 0.75 - Math.sin(lie) * bend) * size;
            double z = (Math.sin(lie) * i * 0.75 + Math.cos(lie) * bend) * size;
            double wide = (1.25 - 0.22 * Math.abs(i)) * size;
            Vec3 p = floor.add(x, 0.01 * (i & 1), z);
            Motes.light(Cell.GLOW, p).flat().size(wide * 1.5, wide * 1.6).tint(h.body(), h.ember()).strength(0.75, 0.55).life(26);
            Motes.light(Cell.GLOW, p.add(0, 0.02, 0)).flat().size(wide * 0.6, wide * 0.6).tint(0xFFFFFF, h.core()).strength(0.95, 0.6).life(26);
            if (Motes.share(3) > 0) {
                Motes.light(Cell.WISP, p.add(0, 0.2, 0)).fly(0, 0.09 + 0.08 * r().nextDouble(), 0).after(r().nextInt(16)).size(0.5 * size, 0.1).roll(angle(), 0.04).tint(h.core(), h.ember()).strength(0.7, 0.03).life(34);
            }
        }
        for (int i = 0; i < 7; i++) {
            Motes.light(Cell.GLOW, floor.add(0, 1.5 + i * 2.6, 0)).size((1.5 - 0.12 * i) * size, (1.7 - 0.12 * i) * size).tint(h.body(), h.ember()).strength(0.34 - 0.035 * i, 0.2 - 0.02 * i).life(27);
        }
        for (int i = Motes.share(16 * size); i > 0; i--) {
            double k = (r().nextDouble() * 2 - 1) * 3 * size;
            Vec3 p = floor.add(Math.cos(lie) * k, 0.1, Math.sin(lie) * k);
            Motes.light(i % 3 == 0 ? Cell.SHARD : Cell.EMBER, p).fly(0.02 * r().nextGaussian(), 0.12 + 0.2 * r().nextDouble(), 0.02 * r().nextGaussian()).drag(0.985).after(r().nextInt(20))
                    .size(i % 3 == 0 ? 0.16 : 0.06, 0.02).roll(angle(), 0.1).tint(h.core(), h.ember()).strength(0.95, 0.04).life(40 + r().nextInt(26));
        }
    }

    // ---- what is about to strike

    /** Ticks for which an omen is seen; a little longer than it takes to strike. */
    private static final int OMEN = 27;

    /** The floor glows where something will strike: a rim that stands and a light that fills it. Once it is full, it is time to be elsewhere. */
    private static void omen(Hues h, Vec3 at, double wide) {
        double g = ground(at.add(0, 0.6, 0));
        Vec3 floor = new Vec3(at.x, g > at.y - 3 ? g : at.y + 0.02, at.z);
        Motes.light(Cell.RING, floor.add(0, 0.03, 0)).flat().size(wide * 1.06, wide * 1.06).tint(h.body(), h.core()).strength(0.95, 0.12).life(OMEN);
        Motes.light(Cell.SURGE, floor.add(0, 0.02, 0)).flat().size(0.15, wide).ease(1).roll(angle(), 0.01).tint(h.ember(), h.body()).strength(0.85, 0.12).life(OMEN);
        Motes.light(Cell.GLOW, floor.add(0, 0.05, 0)).flat().size(wide * 0.6, wide * 1.3).tint(h.ember(), h.body()).strength(0.5, 0.12).life(OMEN);
        for (int i = Motes.share(7 * wide); i > 0; i--) {
            double a = angle();
            Motes.light(Cell.EMBER, floor.add(Math.cos(a) * wide, 0.05, Math.sin(a) * wide)).fly(-Math.cos(a) * 0.01, 0.03 + 0.04 * r().nextDouble(), -Math.sin(a) * 0.01).after(r().nextInt(14))
                    .size(0.045, 0.01).tint(h.core(), h.ember()).strength(0.95, 0.1).life(12 + r().nextInt(8));
        }
    }

    /** And there it strikes. */
    private static void erupt(Hues h, Vec3 at, double wide) {
        if (h == Hues.FIRE) {
            explode(h, at.add(0, 0.4, 0), wide * 0.62);
            return;
        }
        double g = ground(at.add(0, 0.6, 0));
        Vec3 floor = new Vec3(at.x, g > at.y - 3 ? g : at.y + 0.02, at.z);
        Motes.light(Cell.STAR, floor.add(0, 0.6, 0)).size(1.3 * wide, 0.3).tint(0xFFFFFF, h.body()).roll(angle(), 0.05).strength(1, 0.02).life(5);
        Motes.light(Cell.SURGE, floor).flat().size(0.3, 1.7 * wide).ease(2.4).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.85, 0.03).life(13);
        Motes.light(Cell.GLOW, floor.add(0, 0.5, 0)).size(1.2 * wide, 1.9 * wide).tint(h.body(), h.ember()).strength(0.6, 0.02).life(9);
        for (int i = Motes.share(16 * wide); i > 0; i--) {
            double a = angle();
            double d = Math.sqrt(r().nextDouble()) * wide * 0.8;
            double v = 0.16 + 0.26 * r().nextDouble();
            Cell c = i % 3 == 0 ? Cell.SHARD : i % 3 == 1 ? Cell.WISP : Cell.EMBER;
            Motes.light(c, floor.add(Math.cos(a) * d, 0.1, Math.sin(a) * d)).fly(Math.cos(a) * 0.04, v, Math.sin(a) * 0.04).drag(0.93).lift(-0.012).floor(floor.y)
                    .size(c == Cell.EMBER ? 0.06 : 0.22, 0.03).roll(angle(), 0.12).tint(h.core(), h.ember()).strength(0.95, 0.03).life(16 + r().nextInt(16));
        }
        for (int i = Motes.share(5 * wide); i > 0; i--) {
            double a = angle();
            Motes.mist(Cell.CLOUD, floor.add(Math.cos(a) * wide * 0.5, 0.1, Math.sin(a) * wide * 0.5)).fly(Math.cos(a) * 0.06, 0.04, Math.sin(a) * 0.06).drag(0.9).size(0.4, 1.3).roll(angle(), 0.015)
                    .tint(0x9A8C78, 0x5A5046).strength(0.45, 0.06).life(26 + r().nextInt(12));
        }
        if (level != null && h == Hues.STONE) {
            Clash.chips(level, BlockPos.containing(floor.x, floor.y - 0.5, floor.z), floor.add(0, 0.2, 0), new Vec3(0, 0.22, 0), (int) (14 * wide));
        }
    }

    // ---- quiet things

    /** Something is always coming out of those who do not breathe. */
    private static void seep(HumanoidNpc n) {
        switch (n.role().nature()) {
            case WATER -> drip(n);
            case ASH -> {
                Vec3 p = n.position().add((r().nextDouble() - 0.5) * 0.7, 0.5 + r().nextDouble() * 1.3, (r().nextDouble() - 0.5) * 0.7);
                if (r().nextInt(2) == 0) {
                    Motes.light(Cell.EMBER, p).fly(0, 0.02 + 0.02 * r().nextDouble(), 0).shake(0.003).size(0.04, 0.01).tint(0xFFD890, 0xC23A08).strength(0.95, 0.1).life(24 + r().nextInt(16));
                }
                if (n.tickCount % 7 == 0) {
                    Motes.mist(Cell.SMOKE, p).fly(ball(0.008).add(0, 0.02, 0)).size(0.25, 0.9).roll(angle(), 0.01).tint(0x3A322E, 0x1C1816).strength(0.32, 0.2).life(40);
                }
            }
            case DUST -> {
                if (n.tickCount % 6 == 0) {
                    Motes.mist(Cell.SMOKE, n.position().add((r().nextDouble() - 0.5) * 0.6, 0.3 + r().nextDouble(), (r().nextDouble() - 0.5) * 0.6)).fly(ball(0.008)).lift(-0.0008)
                            .size(0.2, 0.6).roll(angle(), 0.01).tint(0xC2B28E, 0x7E705A).strength(0.22, 0.25).life(30);
                }
            }
            case BLIGHT -> {
                if (r().nextInt(4) == 0) {
                    Vec3 p = n.position().add((r().nextDouble() - 0.5) * 0.9, 0.4 + r().nextDouble() * 1.4, (r().nextDouble() - 0.5) * 0.9);
                    Motes.light(Cell.MOTE, p).fly(ball(0.012)).shake(0.004).size(0.05, 0.02).tint(0xE2FF9A, 0x5E7A1C).strength(0.8, 0.3).life(34 + r().nextInt(20));
                }
            }
            case STAR -> {
                if (r().nextInt(3) == 0) {
                    Vec3 p = n.position().add((r().nextDouble() - 0.5) * 0.9, 0.3 + r().nextDouble() * 1.6, (r().nextDouble() - 0.5) * 0.9);
                    Motes.light(r().nextInt(4) == 0 ? Cell.STAR : Cell.WISP, p).fly(0, 0.012, 0).size(0.14, 0.02).roll(angle(), 0.03).tint(0xF0E8FF, 0x5A48B8).strength(0.75, 0.3).life(26);
                }
            }
            default -> {
            }
        }
    }

    private static void drip(HumanoidNpc n) {
        if (r().nextInt(3) == 0) {
            Vec3 p = n.position().add((r().nextDouble() - 0.5) * 0.7, 0.6 + r().nextDouble() * 1.1, (r().nextDouble() - 0.5) * 0.7);
            Motes.light(Cell.DROP, p).lift(-0.012).floor(n.getY() + 0.04).size(0.035, 0.03).tint(0xA8D8EA, 0x3F7C9C).strength(0.55, 0.1).life(18);
        }
        if (n.tickCount % 5 == 0) {
            Motes.mist(Cell.SMOKE, n.position().add(0, 0.15, 0)).fly(ball(0.012)).size(0.4, 0.9).roll(angle(), 0.01).tint(0x7A96A6, 0x506470).strength(0.2, 0.3).life(34);
        }
    }

    /** A body goes: the living leave a breath of dust, everybody else what they were made of. */
    private static void settle(HumanoidNpc n) {
        boolean wet = n.role().nature() == dev.dynasty.combat.Role.Nature.WATER;
        boolean loose = !n.role().breathes();
        double wide = n.getBbHeight() * 0.45;
        for (int i = Motes.share(wet ? 14 : 22); i > 0; i--) {
            Vec3 p = n.position().add((r().nextDouble() - 0.5) * 2 * wide, 0.1 + 0.25 * r().nextDouble(), (r().nextDouble() - 0.5) * 2 * wide);
            Motes.mist(r().nextBoolean() ? Cell.SMOKE : Cell.CLOUD, p).fly(ball(0.018).add(0, 0.012, 0)).drag(0.95).after(r().nextInt(5)).size(0.45, 1.25).roll(angle(), 0.012)
                    .tint(wet ? 0x86A4B2 : 0xA49A8A, wet ? 0x4E6674 : 0x7A7266).strength(0.62, 0.15).life(26 + r().nextInt(18));
        }
        if (loose && !wet) {
            Essence e = Essence.of(n);
            Motes.light(Cell.GLOW, n.position().add(0, 0.1, 0)).flat().size(1.2 * wide, 2.4 * wide).tint(e.light(), e.late()).strength(0.45, 0.1).life(30);
            for (int i = Motes.share(26); i > 0; i--) {
                Vec3 p = n.position().add((r().nextDouble() - 0.5) * 2 * wide, 0.2 + 0.3 * r().nextDouble(), (r().nextDouble() - 0.5) * 2 * wide);
                boolean soul = i % 4 == 0;
                Motes.light(soul ? Cell.WISP : Cell.EMBER, p).fly(ball(0.03).add(0, soul ? 0.05 : 0.07, 0)).lift(soul ? 0 : -0.006).after(r().nextInt(6)).size(soul ? 0.3 : 0.05, 0.02)
                        .roll(soul ? angle() : 0, 0).tint(e.light(), e.late()).strength(0.8, 0.1).life(22 + r().nextInt(16));
            }
        }
        if (!wet) {
            return;
        }
        Motes.light(Cell.GLOW, n.position().add(0, 0.1, 0)).flat().size(1.2 * wide, 2.4 * wide).tint(Hues.LEY.body(), Hues.LEY.ember()).strength(0.45, 0.1).life(30);
        for (int i = Motes.share(26); i > 0; i--) {
            Vec3 p = n.position().add((r().nextDouble() - 0.5) * 2 * wide, 0.2 + 0.3 * r().nextDouble(), (r().nextDouble() - 0.5) * 2 * wide);
            boolean soul = i % 4 == 0;
            Motes.light(soul ? Cell.WISP : Cell.DROP, p).fly(ball(0.03).add(0, soul ? 0.05 : 0.09, 0)).lift(soul ? 0 : -0.014).floor(n.getY() + 0.04).after(r().nextInt(6))
                    .size(soul ? 0.3 : 0.06, 0.03).roll(soul ? angle() : 0, 0).tint(0xBFE6F6, 0x3F7C9C).strength(0.7, 0.1).life(22 + r().nextInt(14));
        }
    }

    private static void invite(Keepsake k) {
        Hues h = k.topic().equals("shard") ? Hues.LEY : Hues.LIGHT;
        Vec3 at = k.position().add(0, 0.35, 0);
        if (k.tickCount % 10 == 0) {
            Motes.light(Cell.GLOW, at).with(k).size(0.7, 0.8).tint(h.body(), h.ember()).strength(0.3, 0.5).life(20);
        }
        if (r().nextInt(4) == 0) {
            Motes.light(Cell.MOTE, around(at, 0.45)).fly(0, 0.012, 0).size(0.05, 0.01).tint(h.core(), h.body()).strength(0.9, 0.3).life(26);
        }
        if (h == Hues.LEY) {
            Motes.light(Cell.WISP, around(at, 0.5)).fly(ball(0.02)).pull(at, 0.004, 0.02).drag(0.97).size(0.35, 0.1).tint(h.core(), h.ember()).strength(0.6, 0.3).life(24);
            if (k.tickCount % 14 == 0) {
                Motes.light(Cell.RING, at).size(0.3, 1.6).ease(1.5).tint(h.core(), h.ember()).strength(0.35, 0.1).life(26);
            }
        }
    }

    /** Lamps, runes and crystals near the eye give off light and sparks. */
    private static void smoulder(BlockPos eye) {
        RandomSource r = r();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = Motes.share(LOOKS); i > 0; i--) {
            p.set(eye.getX() + r.nextInt(2 * NEAR) - NEAR, eye.getY() + r.nextInt(16) - 8, eye.getZ() + r.nextInt(2 * NEAR) - NEAR);
            BlockState s = level.getBlockState(p);
            if (s.isAir()) {
                continue;
            }
            Vec3 at = Vec3.atCenterOf(p);
            Hues h = Hues.LEY;
            if (s.is(DynastyBlocks.LEY_SCONCE) && s.getValue(BlockStateProperties.LIT)) {
                Motes.light(Cell.GLOW, at.add(0, 0.5, 0)).size(1.6, 1.9).tint(h.body(), h.ember()).strength(0.34, 0.5).life(50);
                Motes.fire(Film.FLAME, at.add(0, 0.62, 0)).upright(1.25).size(0.26, 0.26).tint(h.body(), h.body()).play(50 / 15.0, r.nextDouble()).strength(0.85, 0.2).life(50);
                for (int n = 0; n < 5; n++) {
                    Motes.light(n % 2 == 0 ? Cell.MOTE : Cell.WISP, at.add((r.nextDouble() - 0.5) * 0.5, 0.45, (r.nextDouble() - 0.5) * 0.5)).after(n * 9)
                            .fly(0, 0.02 + 0.02 * r.nextDouble(), 0).shake(0.002).size(n % 2 == 0 ? 0.05 : 0.18, 0.01).tint(h.core(), h.ember()).strength(0.8, 0.2).life(30 + r.nextInt(24));
                }
            } else if (s.is(DynastyBlocks.RUNE_TILE) && s.getValue(BlockStateProperties.LIT)) {
                Motes.light(Cell.GLOW, at.add(0, 0.53, 0)).flat().size(0.8, 0.9).tint(h.body(), h.ember()).strength(0.5, 0.5).life(40);
                Motes.light(Cell.WISP, at.add((r.nextDouble() - 0.5) * 0.7, 0.55, (r.nextDouble() - 0.5) * 0.7)).fly(0, 0.014, 0).size(0.2, 0.05).tint(h.core(), h.ember())
                        .strength(0.7, 0.3).life(32);
            } else if (s.is(DynastyBlocks.LEY_CRYSTAL)) {
                Motes.light(Cell.GLOW, at).size(1.2, 1.4).tint(h.body(), h.ember()).strength(0.25, 0.5).life(44);
                Motes.light(Cell.STAR, around(at, 0.5)).size(0.16, 0).tint(h.core(), h.body()).strength(0.9, 0.3).life(14);
            }
        }
    }
}
