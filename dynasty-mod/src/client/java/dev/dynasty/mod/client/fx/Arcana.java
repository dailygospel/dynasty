package dev.dynasty.mod.client.fx;

import dev.dynasty.mod.client.combat.Feel;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.fx.Glow.Cell;
import dev.dynasty.mod.client.fx.Glow.Film;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.magic.SpellSign;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** How the spells look that throw nothing: lightning, stars, runes, wards, walls, and whatever comes when it is called. */
final class Arcana {
    /** Ticks a star can be seen falling, and the way it comes from, in blocks. */
    private static final int FALL = 15;
    private static final Vec3 SKY = new Vec3(9, 30, 6);
    /** Blocks between two kinks of a bolt of lightning. */
    private static final double KINK = 0.85;

    private Arcana() {
    }

    private static RandomSource r() {
        return Motes.random();
    }

    private static double some(double least, double most) {
        return least + (most - least) * r().nextDouble();
    }

    private static double angle() {
        return Spectacle.angle();
    }

    private static Vec3 ball(double radius) {
        return Spectacle.ball(radius);
    }

    private static Vec3 ring(double a, double radius, double up) {
        return new Vec3(Math.cos(a) * radius, up, Math.sin(a) * radius);
    }

    private static boolean isOwnEye(Entity who) {
        Minecraft client = Minecraft.getInstance();
        return who == client.player && client.options.getCameraType().isFirstPerson();
    }

    /** Shakes the view, less the farther away it is. */
    private static void shake(Vec3 at, double force, double close) {
        var me = Minecraft.getInstance().player;
        if (me != null) {
            Feel.shake((float) (force / Math.max(close, me.position().distanceTo(at))));
        }
    }

    // ---- in the hand

    /**
     * What gathers around a hand besides the light that every spell draws in.
     *
     * @param o who casts
     * @param at the hand
     * @param h colours
     * @param k size
     * @param done share of the gesture that has passed
     * @param own whether it is seen through the caster's eyes
     */
    static void gather(Onlooker o, Vec3 at, Hues h, double k, double done, boolean own) {
        LivingEntity who = o.body();
        if (h == Hues.STORM) {
            // Sparks jump between the fingers, ever farther.
            for (int i = 0; i < (own ? 1 : 2); i++) {
                Vec3 to = at.add(ball((0.18 + 0.4 * done) * k));
                bolt(at, to, h, 0.018 * k, 2, 0.35);
                Motes.light(Cell.STAR, to).with(who).size(0.12 * k, 0).tint(h.core(), h.body()).roll(angle(), 0).strength(0.9, 0.05).life(3);
            }
        } else if (h == Hues.STONE || h == Hues.WIND) {
            // Grit is lifted off the ground, or the air begins to turn.
            for (int i = Motes.share(2); i > 0; i--) {
                double a = angle();
                Vec3 from = who.position().add(ring(a, some(0.5, 0.95) * k, 0.05));
                Vec3 v = new Vec3(-Math.sin(a) * 0.09, some(0.05, 0.13), Math.cos(a) * 0.09);
                if (h == Hues.STONE) {
                    Motes.mist(Cell.EMBER, from).with(who).fly(v.scale(0.7)).lift(-0.002).size(0.05 * k, 0.02).tint(0xB89A70, 0x6E563A).strength(0.95, 0.1).life(16);
                } else {
                    Motes.light(Cell.WISP, from).with(who).fly(v).size(0.16 * k, 0.3 * k).tint(h.core(), h.ember()).roll(-a, 0.08).strength(0.4, 0.3).life(12);
                }
            }
        } else if (h == Hues.SPIRIT || h == Hues.GRAVE) {
            // Threads of mist climb out of the ground towards the hand.
            for (int i = Motes.share(1.6); i > 0; i--) {
                double a = angle();
                Motes.light(Cell.WISP, who.position().add(ring(a, some(0.4, 1.1) * k, 0.1))).with(who).pull(at, 0.012, 0.012).drag(0.93).fly(0, 0.05, 0)
                        .size(0.22 * k, 0.05).tint(h.body(), h.ember()).roll(angle(), 0.08).strength(own ? 0.35 : 0.6, 0.3).life(20);
            }
        } else if (h == Hues.STAR && !own) {
            Motes.light(Cell.STREAK, at.add(ball(0.4 * k)).add(0, 1.4 * k, 0)).with(who).fly(0, -0.16 * k, 0).size(0.02, 0.01).streak(1.4).tint(h.core(), h.body())
                    .strength(0.8, 0.2).life(8);
        }
    }

    // ---- cues

    /**
     * Shows one of the cues that are about spells without a missile.
     *
     * @param level level
     * @param fx the cue
     */
    static void show(ClientLevel level, SpellFx fx) {
        Hues h = Hues.of(fx.spell());
        Entity who = level.getEntity(fx.entity());
        Vec3 at = fx.at();
        switch (fx.kind()) {
            case ARC -> arc(who, at, h, fx.size());
            case RADIANCE -> radiance(who, at, h, fx.size());
            case WRAP -> wrap(who, at, h, fx.spell());
            case CLEANSE -> cleanse(who, at, h);
            case CALL -> call(who, at, h, fx.size());
            case PART -> part(at, h, fx.size());
            case LEAP -> leap(who, at, h);
            case LAND -> land(level, at, h, fx.size());
            case EARTH -> earth(level, who, at, h, fx.size());
            case STAR -> star(level, at, h, fx.size());
            case RUNE -> rune(at, h, fx.size());
            case BLOOD -> blood(who, at);
            case BRAND -> brand(who, at, h, fx.size());
            case INSCRIBE -> inscribe(who, at, h);
            default -> {
            }
        }
    }

    /** What is worked into a weapon flares up on whoever it hit. */
    private static void brand(Entity who, Vec3 at, Hues h, double k) {
        double g = Spectacle.ground(at);
        Motes.light(Cell.STAR, at).size(0.75 * k, 0.1).tint(0xFFFFFF, h.body()).roll(angle(), 0.12).strength(0.95, 0.02).life(5);
        Motes.light(Cell.GLOW, at).with(who).size(0.7 * k, 1.05 * k).tint(h.body(), h.ember()).strength(0.6, 0.02).life(8);
        if (h == Hues.FIRE) {
            for (int i = Motes.share(4); i > 0; i--) {
                double tall = some(0.22, 0.4) * k;
                Motes.fire(Glow.Film.FLAME, at.add(ring(angle(), 0.28 * k, some(-0.6, 0.4) * k))).with(who).upright(1).size(tall, tall * 0.5).tint(h.body(), h.ember()).play(1.1, r().nextDouble())
                        .after(r().nextInt(3)).strength(0.95, 0.05).life(14 + r().nextInt(10));
            }
        } else if (h == Hues.STORM) {
            for (int i = 0; i < 2; i++) {
                bolt(at.add(ball(0.55 * k)), at.add(ball(0.55 * k)), h, 0.022, i * 2, 0.3);
            }
        } else if (h == Hues.FROST) {
            Motes.cloud(at).with(who).size(0.4 * k, 0.95 * k).ease(2).roll(angle(), 0.01).tint(0xE6F6FF, 0xC4E4FF).strength(0.4, 0.05).life(18);
        } else if (who != null) {
            // What it takes goes back to whoever struck.
            Motes.light(Cell.RING, at).size(0.2, 0.9 * k).ease(2.4).tint(h.body(), h.ember()).strength(0.9, 0.05).life(9);
        }
        for (int i = Motes.share(12); i > 0; i--) {
            Cell c = h == Hues.FROST ? Cell.SHARD : h == Hues.FIRE || h == Hues.STORM ? Cell.EMBER : Cell.MOTE;
            Motes.light(c, at).fly(ball(some(0.08, 0.2)).add(0, 0.06, 0)).drag(0.9).lift(-0.014).floor(g).size(c == Cell.SHARD ? 0.08 : 0.04, 0.01).streak(c == Cell.EMBER ? 0.8 : 0)
                    .roll(angle(), 0.2).tint(h.core(), h.body()).strength(1, 0.03).life(10 + r().nextInt(14));
        }
    }

    /** Signs run together around somebody, close in on what they hold, and it flashes. */
    private static void inscribe(Entity who, Vec3 at, Hues h) {
        Vec3 floor = at.add(0, 0.04, 0);
        for (int i = 0; i < 3; i++) {
            Motes.light(Cell.SIGNS, floor.add(0, 0.5 * i, 0)).with(who).flat().after(i * 6).size(2.2 - 0.3 * i, 0.5).ease(1.6).roll(angle(), i % 2 == 0 ? 0.05 : -0.05).tint(h.core(), h.ember())
                    .strength(0.95, 0.4).life(24);
        }
        Vec3 heart = at.add(0, 1.15, 0);
        for (int i = Motes.share(60); i > 0; i--) {
            Motes.light(i % 5 == 0 ? Cell.STAR : Cell.MOTE, at.add(ring(angle(), some(1.2, 2.2), some(0.1, 2.2)))).pull(heart, 0.012, 0.012).drag(0.93).after(r().nextInt(12))
                    .size(i % 5 == 0 ? 0.12 : 0.05, 0.01).roll(angle(), 0.08).tint(h.core(), h.body()).strength(0.95, 0.2).life(18 + r().nextInt(8));
        }
        Motes.light(Cell.STAR, heart).with(who).after(24).size(1.5, 0.2).tint(0xFFFFFF, h.body()).roll(0, 0.06).strength(isOwnEye(who) ? 0.4 : 1, 0.02).life(12);
        Motes.light(Cell.SURGE, floor).with(who).flat().after(24).size(0.3, 3).ease(2.4).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.8, 0.03).life(20);
        Motes.light(Cell.GLOW, floor).with(who).flat().after(22).size(1.4, 2.4).tint(h.body(), h.ember()).strength(0.6, 0.05).life(36);
        for (int i = Motes.share(30); i > 0; i--) {
            Motes.light(Cell.EMBER, heart).after(24).fly(ball(some(0.06, 0.2)).add(0, 0.05, 0)).drag(0.92).lift(-0.004).size(0.04, 0.01).streak(0.6).tint(h.core(), h.ember()).strength(1, 0.03)
                    .life(20 + r().nextInt(20));
        }
    }

    /** A crooked line of light: a hot core within a soft glow, with twigs that lead nowhere. */
    private static void bolt(Vec3 from, Vec3 to, Hues h, double wide, int after, double twigs) {
        Vec3 way = to.subtract(from);
        int n = Math.clamp((int) Math.round(way.length() / KINK), 2, 28);
        Vec3 last = from;
        for (int i = 1; i <= n; i++) {
            double k = i / (double) n;
            double loose = Math.min(0.34, way.length() * 0.12) * Math.sin(Math.PI * Math.min(1, k * 1.02));
            Vec3 next = i == n ? to : from.add(way.scale(k)).add(ball(loose));
            Motes.light(Cell.GLOW, last).beam(next).size(wide * 5, wide * 2).tint(h.body(), h.ember()).strength(0.7, 0.01).after(after).life(9);
            Motes.light(Cell.STREAK, last).beam(last.add(next.subtract(last).scale(1.12))).size(wide * 2, wide * 0.5).tint(0xFFFFFF, h.core()).strength(1, 0.01).after(after).life(6);
            if (r().nextDouble() < twigs && way.length() > 1.5) {
                Vec3 twig = next.add(way.normalize().scale(some(0.2, 0.6))).add(ball(0.5));
                Motes.light(Cell.STREAK, next).beam(twig).size(wide * 1.3, 0).tint(h.core(), h.body()).strength(0.85, 0.01).after(after).life(4);
            }
            last = next;
        }
    }

    private static void arc(Entity from, Vec3 at, Hues h, double size) {
        Vec3 start;
        if (from == null) {
            start = at.add(0, 6, 0);
        } else if (isOwnEye(from)) {
            Vec3 look = from.getLookAngle();
            Vec3 left = new Vec3(0, 1, 0).cross(look).normalize();
            start = from.getEyePosition().add(look.scale(0.9)).add(left.scale(0.32)).subtract(0, 0.24, 0);
        } else if (from instanceof LivingEntity l && from.getBbHeight() > 1 && l.distanceToSqr(at) > 0.1) {
            start = l.getBoundingBox().getCenter().add(l.getLookAngle().scale(0.3));
        } else {
            start = from.getBoundingBox().getCenter();
        }
        // It strikes, dies down, and strikes once more along another way.
        bolt(start, at, h, 0.09, 0, 0.55);
        bolt(start, at, h, 0.065, 3, 0.35);
        bolt(start, at, h, 0.075, 7, 0.3);
        bolt(start, at, h, 0.035, 12, 0.1);
        double g = Spectacle.ground(at);
        Motes.light(Cell.STAR, at).size(1.1 * size, 0.2).tint(0xFFFFFF, h.body()).roll(angle(), 0.3).strength(1, 0.01).life(5);
        Motes.light(Cell.GLOW, at).size(1.2 * size, 1.7 * size).tint(h.body(), h.ember()).strength(0.75, 0.02).life(9);
        for (int i = Motes.share(3); i > 0; i--) {
            Motes.light(Cell.ARC, at.add(ball(0.35 * size))).size(0.5 * size, 0.42 * size).roll(angle(), 0).tint(h.core(), h.ember()).after(2 + r().nextInt(9)).strength(0.95, 0.05).life(3);
        }
        for (int i = Motes.share(16 * size); i > 0; i--) {
            Motes.light(Cell.EMBER, at).fly(ball(some(0.08, 0.28)).add(0, 0.08, 0)).drag(0.9).lift(-0.016).floor(g).size(0.032, 0.01).streak(0.9).tint(h.core(), h.body())
                    .strength(1, 0.02).life(9 + r().nextInt(14));
        }
        if (at.y - g < 1.8) {
            Motes.light(Cell.GLOW, new Vec3(at.x, g, at.z)).flat().size(1.8 * size, 1.1 * size).tint(h.body(), h.ember()).strength(0.5, 0.02).life(12);
            // Where it went into the ground.
            Motes.mist(Cell.CLOUD, new Vec3(at.x, g + 0.005, at.z)).flat().size(0.6 * size, 0.7 * size).roll(angle(), 0).tint(0x17131C, 0x221C28).strength(0.6, 0.03).life(80);
            for (int i = 0; i < 3; i++) {
                double a = angle();
                bolt(at, new Vec3(at.x + Math.cos(a) * size, g + 0.05, at.z + Math.sin(a) * size), h, 0.03, 1 + i * 3, 0);
            }
        }
        // It goes on crackling over whoever was hit, and they smoke.
        for (int i = Motes.share(6 * size); i > 0; i--) {
            Motes.light(Cell.ARC, at.add(ball(0.42 * size))).size(0.34 * size, 0.28 * size).roll(angle(), 0).tint(h.core(), h.body()).after(8 + r().nextInt(20)).strength(0.9, 0.05).life(3);
        }
        for (int i = Motes.share(5 * size); i > 0; i--) {
            Motes.cloud(at.add(ball(0.3 * size))).fly(ball(0.012).add(0, 0.035, 0)).drag(0.96).after(4 + r().nextInt(12)).size(0.18 * size, 0.6 * size).ease(1.6).roll(angle(), 0.012)
                    .tint(0x57505F, 0x8A8494).strength(0.5, 0.1).life(26 + r().nextInt(16));
        }
        shake(at, 2.4 * size, 2);
    }

    private static void radiance(Entity who, Vec3 at, Hues h, double radius) {
        boolean own = isOwnEye(who);
        Vec3 floor = at.add(0, 0.07, 0);
        int life = 18;
        double rim = radius / 0.92;
        Motes.light(Cell.SURGE, floor).flat().size(0.4, rim).ease(2).roll(angle(), 0.01).tint(0xFFFFFF, h.body()).strength(1, 0.02).life(life);
        Motes.light(Cell.SURGE, floor.add(0, 0.5, 0)).flat().size(0.3, rim * 0.86).ease(2).roll(angle(), -0.01).tint(h.core(), h.ember()).strength(0.55, 0.02).after(2).life(life);
        Motes.light(Cell.SIGNS, floor).flat().size(0.6, radius * 0.6).ease(3).roll(angle(), 0.015).tint(h.core(), h.ember()).strength(0.9, 0.04).life(44);
        Motes.light(Cell.GLOW, floor).flat().size(radius * 0.5, radius).tint(h.body(), h.ember()).strength(0.55, 0.02).life(28);
        if (!own) {
            Motes.light(Cell.STAR, at.add(0, 1.2, 0)).size(2.4, 0.4).tint(0xFFFFFF, h.body()).roll(0, 0.03).strength(1, 0.02).life(8);
            Motes.light(Cell.GLOW, at.add(0, 1, 0)).size(1.6, 2.8).tint(h.core(), h.ember()).strength(0.8, 0.02).life(14);
        }
        // Rays that lean outwards, like those behind the head of a saint.
        int rays = Motes.share(18);
        for (int i = 0; i < rays; i++) {
            double a = i * Math.TAU / Math.max(1, rays) + some(-0.1, 0.1);
            Vec3 foot = at.add(ring(a, own ? 1.4 : 0.5, 0.2));
            Motes.light(Cell.GLOW, foot).beam(foot.add(ring(a, some(1.4, 2.6), some(1.6, 3.4)))).fly(ring(a, 0.12, 0.03)).drag(0.88).size(0.2, 0.05).tint(h.core(), h.ember())
                    .strength(own ? 0.35 : 0.6, 0.04).after(r().nextInt(3)).life(18 + r().nextInt(10));
        }
        double pace = radius / life * 1.6;
        for (int i = Motes.share(70); i > 0; i--) {
            double a = angle();
            Motes.light(i % 4 == 0 ? Cell.STAR : Cell.MOTE, floor.add(ring(a, 0.5, some(0, 0.7)))).fly(ring(a, pace * some(0.6, 1.1), some(0, 0.05))).drag(0.93).lift(0.001)
                    .size(i % 4 == 0 ? 0.16 : 0.08, 0.02).roll(angle(), 0.04).tint(h.core(), h.body()).strength(0.95, 0.04).life(22 + r().nextInt(24));
        }
        shake(at, 6, 3);
    }

    private static void wrap(Entity who, Vec3 at, Hues h, String spell) {
        double tall = who == null ? 1.8 : who.getBbHeight();
        boolean own = isOwnEye(who);
        Vec3 mid = at.add(0, tall * 0.5, 0);
        Vec3 floor = at.add(0, 0.05, 0);
        Motes.light(Cell.SIGNS, floor).with(who).flat().size(0.3, 1.35).ease(3).roll(angle(), 0.04).tint(h.core(), h.ember()).strength(0.95, 0.08).life(30);
        Motes.light(Cell.SURGE, floor).with(who).flat().size(1.7, 0.5).ease(2).roll(angle(), 0).tint(h.body(), h.ember()).strength(0.7, 0.05).life(12);
        if (h == Hues.STONE) {
            // Slabs come from all around and close over the skin.
            for (int i = Motes.share(own ? 14 : 34); i > 0; i--) {
                double a = angle();
                Vec3 to = at.add(ring(a, own ? 0.7 : 0.34, some(0.1, tall)));
                Vec3 from = at.add(ring(a, some(1.3, 1.9), 0.05));
                Motes.mist(Cell.SHARD, from).with(who).fly(to.subtract(from).scale(1 / 9.0)).size(some(0.1, 0.2), 0.16).roll(angle(), 0.12).tint(0xCBB188, 0x8C7452)
                        .strength(1, 0.05).after(r().nextInt(6)).life(10);
            }
            for (int i = Motes.share(8); i > 0; i--) {
                Motes.cloud(floor.add(ring(angle(), 0.7, 0))).fly(ball(0.03)).drag(0.92).size(0.3, 0.95).ease(2).roll(angle(), 0.01).tint(0xB6A588, 0x7E705C).strength(0.45, 0.06)
                        .life(26 + r().nextInt(12));
            }
            Motes.light(Cell.GLOW, mid).with(who).size(0.8, 1.2).tint(h.core(), h.ember()).strength(own ? 0.2 : 0.55, 0.1).after(10).life(12);
            return;
        }
        // A shell that closes from the ground up, ring by ring.
        for (int i = 0; i < 7; i++) {
            double up = i / 6.0;
            double wide = 0.25 + 0.85 * Math.sin(Math.PI * (0.12 + 0.8 * up));
            Motes.light(Cell.SURGE, floor.add(0, tall * 1.12 * up, 0)).with(who).flat().size(wide * 1.5, wide).ease(2).roll(angle(), 0.06).tint(h.core(), h.ember())
                    .strength(own ? 0.3 : 0.62, 0.15).after(i * 2).life(16);
        }
        if (own) {
            // From within: plates that close around the view, one after the other, and are gone before they are in the way.
            double facing = Math.toRadians(who.getYRot() + 90);
            for (int i = 0; i < 9; i++) {
                double a = facing + (i - 4) * 0.27;
                for (double up : new double[] {0.75, 1.55, 2.35}) {
                    Vec3 p = at.add(ring(a, 1.75, up + (i % 2) * 0.22));
                    int after = 3 + Math.abs(i - 4) * 2 + (int) (up * 1.5);
                    Motes.light("mirror".equals(spell) ? Cell.SHARD : Cell.SIGNS, p).with(who).size(0.34, 0.24).tint(h.core(), h.ember()).roll("mirror".equals(spell) ? some(-0.4, 0.4) : angle(), 0.01)
                            .strength(up > 1 && up < 2 && Math.abs(i - 4) < 2 ? 0.25 : 0.6, 0.12).after(after).life(16);
                }
            }
        } else {
            Motes.light(Cell.RING, mid).with(who).size(1.9, 1.2).ease(2).tint(h.core(), h.body()).strength(0.85, 0.1).after(6).life(18);
            Motes.light(Cell.STAR, mid).with(who).size(0.2, 1.3).tint(0xFFFFFF, h.body()).roll(0, 0).strength("mirror".equals(spell) ? 0.9 : 0.5, 0.4).after(12).life(9);
        }
        for (int i = Motes.share(26); i > 0; i--) {
            double a = angle();
            Motes.light(i % 3 == 0 ? Cell.SHARD : Cell.MOTE, at.add(ring(a, 1.05, some(0, 0.4)))).with(who).fly(-Math.sin(a) * 0.09, some(0.05, 0.12), Math.cos(a) * 0.09)
                    .drag(0.96).size(0.09, 0.02).roll(angle(), 0.1).tint(h.core(), h.body()).strength(0.95, 0.1).after(r().nextInt(8)).life(18 + r().nextInt(10));
        }
    }

    private static void cleanse(Entity who, Vec3 at, Hues h) {
        double tall = who == null ? 1.8 : who.getBbHeight();
        boolean own = isOwnEye(who);
        // Clear water made of light runs down, and what was bad leaves as smoke.
        for (int i = Motes.share(30); i > 0; i--) {
            double a = angle();
            Motes.light(Cell.DROP, at.add(ring(a, own ? 0.8 : some(0.2, 0.5), tall * 1.15))).with(who).fly(0, -some(0.05, 0.12), 0).lift(-0.004).floor(at.y + 0.03)
                    .after(r().nextInt(12)).size(0.07, 0.03).tint(0xFFFFFF, 0xBFE8FF).strength(0.9, 0.08).life(16 + r().nextInt(6));
        }
        for (int i = Motes.share(9); i > 0; i--) {
            double a = angle();
            Motes.mist(Cell.SMOKE, at.add(ring(a, 0.35, some(0.3, tall)))).fly(ring(a, 0.05, 0.02)).drag(0.95).after(4 + r().nextInt(6)).size(0.14, 0.5).roll(angle(), 0.02)
                    .tint(0x4A4038, 0x2C2622).strength(0.55, 0.1).life(22 + r().nextInt(10));
        }
        Motes.light(Cell.RING, at.add(0, tall * 1.1, 0)).with(who).fly(0, -tall / 16, 0).flat().size(0.75, 0.9).tint(h.core(), h.body()).strength(own ? 0.4 : 0.9, 0.1).life(16);
    }

    /** Something steps out of a gate of mist. */
    private static void call(Entity who, Vec3 at, Hues h, double size) {
        if (size < 0.8) {
            // A blade draws itself in the hand.
            Motes.light(Cell.STAR, at).size(0.7, 0.1).tint(0xFFFFFF, h.body()).roll(angle(), 0.05).strength(0.95, 0.05).life(9);
            Vec3 look = who == null ? new Vec3(0, 0, 1) : who.getLookAngle();
            for (int i = Motes.share(18); i > 0; i--) {
                Vec3 p = at.add(look.scale(some(0, 0.9))).add(0, some(0, 0.5), 0).add(ball(0.06));
                Motes.light(i % 2 == 0 ? Cell.MOTE : Cell.WISP, p).with(who).fly(0, 0.012, 0).size(i % 2 == 0 ? 0.05 : 0.13, 0.01).roll(angle(), 0.06).tint(h.core(), h.body())
                        .strength(0.8, 0.1).after(r().nextInt(6)).life(14 + r().nextInt(12));
            }
            return;
        }
        Vec3 floor = at.add(0, 0.05, 0);
        Motes.light(Cell.SIGNS, floor).flat().size(0.2, 1.7).ease(3).roll(angle(), 0.05).tint(h.core(), h.ember()).strength(1, 0.05).life(46);
        Motes.light(Cell.GLOW, floor).flat().size(1.2, 2.2).tint(h.body(), h.ember()).strength(0.7, 0.08).life(40);
        Motes.light(Cell.SURGE, floor).flat().size(0.2, 2.6).ease(2.4).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.6, 0.03).life(16);
        for (int i = Motes.share(10); i > 0; i--) {
            double a = angle();
            Motes.light(Cell.GLOW, floor.add(ring(a, some(0.5, 1), 0.8))).upright(some(5, 9)).size(0.12, 0.03).fly(0, 0.03, 0).tint(h.core(), h.ember()).strength(0.5, 0.2)
                    .after(r().nextInt(6)).life(22 + r().nextInt(10));
        }
        for (int i = Motes.share(34); i > 0; i--) {
            double a = angle();
            double d = some(0.3, 1.3);
            Motes.light(i % 3 == 0 ? Cell.MOTE : Cell.WISP, floor.add(ring(a, d, 0))).fly(-Math.sin(a) * 0.08, some(0.03, 0.1), Math.cos(a) * 0.08).drag(0.96)
                    .after(r().nextInt(14)).size(i % 3 == 0 ? 0.08 : 0.32, 0.04).roll(angle(), 0.07).tint(h.core(), h.ember()).strength(0.8, 0.15).life(20 + r().nextInt(18));
        }
        for (int i = Motes.share(7); i > 0; i--) {
            Motes.cloud(floor.add(ring(angle(), 0.6, 0.1))).fly(ball(0.02)).size(0.4, 1.3).ease(1.6).roll(angle(), 0.01).tint(0x8FB4AC, 0x4C6A68).strength(0.4, 0.1)
                    .life(34 + r().nextInt(16));
        }
        if (h == Hues.GRAVE) {
            // Earth is thrown aside.
            BlockPos below = BlockPos.containing(at.x, at.y - 0.2, at.z);
            Clash.chips(Minecraft.getInstance().level, below, floor, new Vec3(0, 0.2, 0), Motes.share(26));
        }
    }

    private static void part(Vec3 at, Hues h, double size) {
        Motes.light(Cell.GLOW, at.add(0, 0.6, 0)).size(0.7 * size, 1.5 * size).tint(h.core(), h.ember()).strength(0.7, 0.06).life(18);
        Motes.light(Cell.SURGE, at.add(0, 0.05, 0)).flat().size(0.2, 1.8 * size * size).ease(2).tint(h.core(), h.ember()).strength(0.7, 0.03).life(16);
        for (int i = Motes.share(36 * size); i > 0; i--) {
            Vec3 p = at.add(some(-0.45, 0.45), some(0.1, 1.2), some(-0.45, 0.45));
            Motes.light(i % 3 == 0 ? Cell.MOTE : Cell.WISP, p).fly(ball(0.03).add(0, some(0.02, 0.08), 0)).shake(0.004).drag(0.96).after(r().nextInt(10))
                    .size(i % 3 == 0 ? 0.08 : 0.28, 0.02).roll(angle(), 0.05).tint(h.core(), h.ember()).strength(0.85, 0.12).life(22 + r().nextInt(22));
        }
        if (size > 1.2) {
            shake(at, 3, 3);
        }
    }

    private static void leap(Entity who, Vec3 at, Hues h) {
        Vec3 floor = at.add(0, 0.06, 0);
        Motes.light(Cell.SURGE, floor).flat().size(0.2, 2.2).ease(2.6).roll(angle(), 0.02).tint(h.core(), h.ember()).strength(0.8, 0.02).life(14);
        Motes.light(Cell.SIGNS, floor).flat().size(0.4, 1.1).ease(3).roll(angle(), 0.08).tint(h.core(), h.ember()).strength(0.8, 0.04).life(20);
        for (int i = Motes.share(12); i > 0; i--) {
            double a = angle();
            Motes.cloud(floor.add(ring(a, 0.4, 0.05))).fly(ring(a, some(0.08, 0.2), 0.015)).drag(0.88).size(0.25, 0.9).ease(2).roll(angle(), 0.02).tint(0xDAD6C8, 0xA8A294)
                    .strength(0.45, 0.04).life(18 + r().nextInt(12));
        }
        // The wind goes along for a while.
        for (int i = Motes.share(isOwnEye(who) ? 8 : 20); i > 0; i--) {
            double a = angle();
            Motes.light(Cell.WISP, at.add(ring(a, 0.55, some(-0.1, 0.8)))).with(who).fly(-Math.sin(a) * 0.1, -0.05, Math.cos(a) * 0.1).drag(0.95).after(r().nextInt(14))
                    .size(0.24, 0.42).roll(-a, 0.1).tint(h.core(), h.ember()).strength(0.5, 0.2).life(12);
        }
    }

    private static void land(ClientLevel level, Vec3 at, Hues h, double size) {
        Vec3 floor = at.add(0, 0.06, 0);
        BlockPos below = BlockPos.containing(at.x, at.y - 0.2, at.z);
        int[] dust = Clash.dust(level, below);
        Motes.light(Cell.SURGE, floor).flat().size(0.3, 1.1 * size).ease(2.4).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.6, 0.02).life(12);
        for (int i = Motes.share(9 * size); i > 0; i--) {
            double a = angle();
            Motes.cloud(floor.add(ring(a, 0.5, 0))).fly(ring(a, some(0.06, 0.12) * size, 0.02)).drag(0.88).size(0.35, 1.1).ease(2).roll(angle(), 0.015).tint(dust[0], dust[1])
                    .strength(0.55, 0.04).life(22 + r().nextInt(16));
        }
        Clash.chips(level, below, floor, new Vec3(0, 0.14, 0), Motes.share(12 * size));
        shake(at, 3 * size, 2);
    }

    /** Rubble leaps up along the foot of the wall. */
    private static void earth(ClientLevel level, Entity who, Vec3 at, Hues h, double width) {
        Vec3 look = who == null ? new Vec3(0, 0, 1) : Vec3.directionFromRotation(0, who.getYRot());
        Vec3 side = new Vec3(-look.z, 0, look.x);
        for (double i = -width / 2; i <= width / 2; i += 0.5) {
            Vec3 foot = at.add(side.scale(i));
            for (double front : new double[] {-0.65, 0.65}) {
                Vec3 p = foot.add(look.scale(front));
                double g = Spectacle.ground(p.add(0, 1, 0));
                if (g < at.y - 3) {
                    continue;
                }
                Vec3 base = new Vec3(p.x, g, p.z);
                BlockPos below = BlockPos.containing(p.x, g - 0.2, p.z);
                Clash.chips(level, below, base, look.scale(0.08 * Math.signum(front)).add(0, 0.16, 0), Motes.share(5));
                int[] dust = Clash.dust(level, below);
                Motes.cloud(base.add(0, 0.2, 0)).fly(look.scale(0.05 * Math.signum(front)).add(0, 0.03, 0)).drag(0.92).size(0.35, 1.15).ease(1.8).roll(angle(), 0.012)
                        .tint(dust[0], dust[1]).strength(0.6, 0.05).after(r().nextInt(4)).life(26 + r().nextInt(18));
            }
            Motes.light(Cell.GLOW, foot.add(0, 1.3, 0)).upright(3).size(0.45, 0.2).tint(h.core(), h.ember()).strength(0.5, 0.04).life(14);
            Motes.light(Cell.EMBER, foot.add(0, some(0.2, 2), 0)).fly(ball(0.05).add(0, 0.06, 0)).lift(-0.006).size(0.05, 0.01).tint(h.core(), h.ember()).strength(1, 0.05)
                    .life(20 + r().nextInt(12));
        }
        shake(at, 7, 3);
    }

    private static void star(ClientLevel level, Vec3 at, Hues h, double radius) {
        double k = radius / 3.2;
        Spectacle.explode(h, at.add(0, 0.5, 0), Math.min(3, 1.5 * k));
        Vec3 floor = new Vec3(at.x, Spectacle.ground(at) + 0.02, at.z);
        Motes.light(Cell.STAR, at.add(0, 0.8, 0)).size(5 * k, 0.6).tint(0xFFFFFF, h.body()).roll(0, 0.02).strength(1, 0.01).life(7);
        Motes.light(Cell.GLOW, at.add(0, 0.8, 0)).size(4 * k, 6 * k).tint(h.core(), h.ember()).strength(0.8, 0.01).life(12);
        // The way it came from still glows.
        Motes.light(Cell.GLOW, at).beam(at.add(SKY.scale(0.6))).size(0.7, 0.1).tint(h.core(), h.ember()).strength(0.55, 0.01).life(16);
        for (int i = 0; i < 2; i++) {
            Motes.light(Cell.SURGE, floor.add(0, 0.06 + i * 0.3, 0)).flat().size(0.4, (1.5 - 0.35 * i) * radius).ease(2.4).roll(angle(), 0).tint(h.core(), h.ember())
                    .strength(0.9 - 0.3 * i, 0.02).after(i * 2).life(16);
        }
        BlockPos below = BlockPos.containing(at.x, at.y - 0.4, at.z);
        int[] dust = Clash.dust(level, below);
        Clash.chips(level, below, floor, new Vec3(0, 0.34, 0), Motes.share(50));
        for (int i = Motes.share(18); i > 0; i--) {
            double a = angle();
            Motes.cloud(floor.add(ring(a, radius * 0.4, 0.2))).fly(ring(a, some(0.12, 0.24), some(0.01, 0.06))).drag(0.9).size(0.7, 2.1).ease(2).roll(angle(), 0.012)
                    .tint(dust[0], dust[1]).strength(0.6, 0.04).life(34 + r().nextInt(26));
        }
        for (int i = Motes.share(26); i > 0; i--) {
            // Splinters of the star fly in high arcs and burn out.
            double a = angle();
            Motes.light(Cell.EMBER, at.add(0, 0.4, 0)).fly(ring(a, some(0.12, 0.34), some(0.25, 0.55))).drag(0.985).lift(-0.034).floor(floor.y).size(0.075, 0.02).streak(1.3)
                    .tint(0xFFFFFF, h.body()).strength(1, 0.01).life(30 + r().nextInt(22));
        }
        shake(at, 26, 4);
    }

    private static void rune(Vec3 at, Hues h, double radius) {
        Vec3 floor = at.add(0, -0.12, 0);
        Motes.light(Cell.SIGNS, floor).flat().size(0.8, radius * 1.15).ease(3).roll(angle(), 0.09).tint(0xFFFFFF, h.body()).strength(1, 0.02).life(16);
        Motes.light(Cell.SURGE, floor).flat().size(0.3, radius * 1.2).ease(2.4).roll(angle(), 0).tint(h.core(), h.ember()).strength(0.9, 0.02).life(12);
        Motes.light(Cell.GLOW, at.add(0, 0.7, 0)).size(1.4, 2.6).tint(h.core(), h.ember()).strength(0.85, 0.02).life(10);
        int n = Motes.share(16);
        for (int i = 0; i < n; i++) {
            double a = i * Math.TAU / Math.max(1, n);
            Vec3 foot = floor.add(ring(a, radius * 0.45, 0));
            Motes.light(Cell.GLOW, foot).beam(foot.add(ring(a, 0.35, some(1.8, 3.2)))).fly(ring(a, 0.05, 0.08)).drag(0.85).size(0.17, 0.03).tint(h.core(), h.ember())
                    .strength(0.85, 0.02).life(12 + r().nextInt(8));
        }
        for (int i = Motes.share(40); i > 0; i--) {
            double a = angle();
            Motes.light(i % 2 == 0 ? Cell.SHARD : Cell.EMBER, floor.add(ring(a, radius * 0.4 * r().nextDouble(), 0.1))).fly(ring(a, some(0.02, 0.14), some(0.16, 0.42))).drag(0.93)
                    .lift(-0.02).floor(floor.y).size(i % 2 == 0 ? 0.13 : 0.05, 0.03).roll(angle(), 0.2).tint(h.core(), h.body()).strength(1, 0.02).life(18 + r().nextInt(20));
        }
        shake(at, 8, 3);
    }

    private static void blood(Entity who, Vec3 at) {
        double g = Spectacle.ground(at);
        for (int i = Motes.share(7); i > 0; i--) {
            Motes.mist(Cell.DROP, at.add(ball(0.12))).fly(ball(0.05).add(0, 0.02, 0)).lift(-0.02).floor(g).size(0.05, 0.03).tint(0x8C1410, 0x4A0806).strength(0.95, 0.03)
                    .life(14 + r().nextInt(8));
        }
        if (who != null && r().nextInt(2) == 0 && g > at.y - 3) {
            Motes.mist(Cell.EMBER, new Vec3(at.x + some(-0.2, 0.2), g + 0.005, at.z + some(-0.2, 0.2))).flat().size(0.08, 0.14).ease(3).roll(angle(), 0).tint(0x6A0E0A, 0x3C0604)
                    .strength(0.85, 0.05).after(6).life(110);
        }
    }

    // ---- signs on the ground

    /**
     * Keeps a sign alight, tick by tick.
     *
     * @param s a rune, or the mark of a star
     */
    static void burn(SpellSign s) {
        if (s.spell().isEmpty()) {
            return;
        }
        Hues h = Hues.of(s.spell());
        Vec3 floor = s.position().add(0, 0.03, 0);
        int t = s.tickCount;
        if (s.isRune()) {
            // Wakes brightly, then sleeps: whoever looks for it finds it.
            double awake = t < 14 ? 1 : 0.42 + 0.12 * Math.sin(t * 0.12);
            if (t == 1) {
                Motes.light(Cell.SURGE, floor).flat().size(1.6, 0.4).ease(2).tint(h.core(), h.ember()).strength(0.9, 0.05).life(12);
            }
            if (t % 5 == 1) {
                Motes.light(Cell.SIGNS, floor).flat().size(0.86, 0.86).roll(t * 0.012, 0.012).tint(h.core(), h.ember()).strength(awake, 0.5).life(10);
                Motes.light(Cell.GLOW, floor).flat().size(0.75, 0.75).tint(h.body(), h.ember()).strength(awake * 0.5, 0.5).life(10);
            }
            if (r().nextInt(7) == 0) {
                Motes.light(Cell.MOTE, floor.add(ring(angle(), some(0.2, 0.75), 0))).fly(0, some(0.012, 0.03), 0).size(0.045, 0.01).tint(h.core(), h.body()).strength(0.8, 0.2).life(26);
            }
            return;
        }
        double done = Math.min(1, t / (double) Math.max(1, s.life()));
        double wide = s.radius();
        if (t % 3 == 1) {
            // The circle draws together towards the moment of the blow.
            Motes.light(Cell.SIGNS, floor).flat().size(wide, wide * 0.97).roll(t * 0.05, 0.05).tint(h.core(), h.ember()).strength(0.35 + 0.6 * done, 0.5).life(6);
            Motes.light(Cell.RING, floor).flat().size(wide * (1.7 - 0.9 * done), wide * (1.55 - 0.9 * done)).tint(h.body(), h.ember()).strength(0.7 * done, 0.4).life(5);
            Motes.light(Cell.GLOW, floor).flat().size(wide * 0.9, wide).tint(h.body(), h.ember()).strength(0.15 + 0.5 * done, 0.5).life(6);
        }
        for (int i = Motes.share(1.5); i > 0; i--) {
            Motes.light(Cell.EMBER, floor.add(ring(angle(), wide * Math.sqrt(r().nextDouble()), 0))).fly(0, some(0.03, 0.12) * (0.4 + done), 0).size(0.04, 0.01).tint(h.core(), h.ember())
                    .strength(1, 0.1).life(16);
        }
        int left = s.life() - t;
        if (left <= FALL && left >= 0) {
            Vec3 here = s.position().add(SKY.scale(left / (double) FALL));
            Vec3 before = s.position().add(SKY.scale((left + 1) / (double) FALL));
            Motes.light(Cell.STAR, here).size(2.6, 2.2).tint(0xFFFFFF, h.body()).roll(t * 0.3, 0).strength(1, 0.01).life(2);
            Motes.light(Cell.GLOW, here).size(2.2, 1.6).tint(h.core(), h.ember()).strength(0.9, 0.01).life(3);
            Motes.light(Cell.GLOW, before).beam(here).size(0.55, 0.1).tint(h.core(), h.ember()).strength(0.8, 0.01).life(12);
            for (int i = 0; i < 4; i++) {
                Vec3 p = before.add(here.subtract(before).scale(i / 4.0));
                Motes.fire(Film.BURST, p).fly(ball(0.03)).size(0.6, 1.1).roll(angle(), 0.04).tint(h.body(), h.body()).play(0.84, 0.14).strength(0.95, 0.02).life(14 + r().nextInt(8));
                Motes.light(Cell.EMBER, p).fly(ball(0.12)).drag(0.95).lift(-0.01).size(0.06, 0.01).streak(0.7).tint(h.core(), h.ember()).strength(1, 0.02).life(18 + r().nextInt(14));
            }
        }
    }
}
