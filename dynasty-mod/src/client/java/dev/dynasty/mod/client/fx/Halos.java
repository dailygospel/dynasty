package dev.dynasty.mod.client.fx;

import dev.dynasty.mod.client.fx.Glow.Cell;
import dev.dynasty.mod.combat.Enchanted;
import dev.dynasty.mod.magic.AuraState;
import dev.dynasty.mod.magic.AuraState.Mark;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** What lies on people for a while, as the server tells it: wards, stone skin, mirrors, wounds that bleed. */
public final class Halos {
    /** Ticks for which news about somebody who is not here yet is kept. */
    private static final int PATIENCE = 100;

    private static final class Seen {
        private AuraState state;
        private int missing;
    }

    private static final Map<Integer, Seen> SEEN = new HashMap<>();

    private Halos() {
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(AuraState.TYPE, (s, context) -> {
            if (s.isPlain()) {
                SEEN.remove(s.entity());
            } else {
                Seen seen = SEEN.computeIfAbsent(s.entity(), i -> new Seen());
                seen.state = s;
                seen.missing = 0;
            }
        });
    }

    static void clear() {
        SEEN.clear();
    }

    /**
     * @param who anybody
     * @return share of their ward that still holds; 0 if they have none
     */
    public static float ward(Entity who) {
        Seen s = SEEN.get(who.getId());
        return s == null ? 0 : s.state.ward();
    }

    /**
     * @param who anybody
     * @param mark a mark
     * @return whether it lies on them
     */
    public static boolean has(Entity who, Mark mark) {
        Seen s = SEEN.get(who.getId());
        return s != null && s.state.has(mark);
    }

    /** A weapon with magic in it sheds a little of its light on whoever stands around with it. */
    private static void shine(LivingEntity who) {
        var marks = Enchanted.blade(who);
        if (marks.isEmpty() || who.isInvisible()) {
            return;
        }
        Hues h = Hues.of(marks.getLast().id());
        double a = Math.toRadians(who.yBodyRot);
        // Beside the right hip, where a blade hangs or is carried.
        boolean own = who == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        Vec3 look = who.getLookAngle();
        Vec3 hand = own ? who.getEyePosition().add(look.scale(0.95)).add(-Math.cos(a) * 0.42, 0.1 - 0.35 * Motes.random().nextDouble(), -Math.sin(a) * 0.42) : who.position().add(-Math.cos(a) * 0.42 - Math.sin(a) * 0.35, 0.75 + 0.5 * Motes.random().nextDouble(), -Math.sin(a) * 0.42 + Math.cos(a) * 0.35);
        if (Motes.share(own ? 0.4 : 0.9) > 0) {
            Motes.light(h == Hues.FROST ? Cell.FLAKE : h.isHot() || h == Hues.STORM ? Cell.EMBER : Cell.MOTE, hand.add(Spectacle.ball(own ? 0.08 : 0.16))).fly(0, h == Hues.FROST ? -0.012 : 0.014, 0).drag(0.97).size(h == Hues.FROST ? own ? 0.03 : 0.08 : own ? 0.018 : 0.05, 0.01)
                    .roll(Spectacle.angle(), 0.05).tint(h.core(), h.body()).strength(0.9, 0.2).life(18);
        }
    }

    static void tick(ClientLevel level) {
        level.players().forEach(Halos::shine);
        SEEN.values().removeIf(s -> {
            if (!(level.getEntity(s.state.entity()) instanceof LivingEntity who)) {
                return ++s.missing > PATIENCE;
            }
            if (!who.isAlive()) {
                return true;
            }
            s.missing = 0;
            glow(who, s.state);
            return false;
        });
    }

    private static void glow(LivingEntity who, AuraState s) {
        Minecraft client = Minecraft.getInstance();
        boolean own = who == client.player && client.options.getCameraType().isFirstPerson();
        double tall = who.getBbHeight();
        double k = Math.max(0.6, tall / 1.8);
        int t = who.tickCount + who.getId() * 7;
        Vec3 floor = who.position().add(0, 0.05, 0);
        Vec3 mid = who.position().add(0, tall * 0.5, 0);
        if (s.ward() > 0) {
            shell(who, Hues.WARD, floor, mid, t, k, 0.35 + 0.65 * s.ward(), own);
        }
        if (s.has(Mark.MIRROR)) {
            shell(who, Hues.SILVER, floor, mid, t + 4, k * 1.06, 0.8, own);
            if (!own && t % 3 == 0) {
                // Light slides over it as over polished steel.
                double a = t * 0.35;
                Motes.light(Cell.SHARD, mid.add(Math.cos(a) * 0.8 * k, Math.sin(t * 0.11) * 0.7 * k, Math.sin(a) * 0.8 * k)).with(who).size(0.2 * k, 0.02).roll(a, 0.1)
                        .tint(0xFFFFFF, Hues.SILVER.body()).strength(0.9, 0.2).life(9);
            }
        }
        if (s.has(Mark.STONE) && !own) {
            if (t % 7 == 0) {
                Motes.mist(Cell.SHARD, around(who, tall, 0.36)).with(who).fly(0, -0.01, 0).lift(-0.004).size(0.07, 0.04).roll(Spectacle.angle(), 0.1).tint(0xBFA780, 0x7A6446)
                        .strength(0.9, 0.1).life(16);
            }
            if (t % 12 == 0) {
                Motes.light(Cell.GLOW, floor).with(who).flat().size(0.8 * k, 0.9 * k).tint(Hues.STONE.body(), Hues.STONE.ember()).strength(0.4, 0.5).life(24);
            }
        }
        if (s.has(Mark.BARE) && !own && t % 10 == 0) {
            Motes.light(Cell.SURGE, mid).with(who).size(0.7 * k, 0.35 * k).tint(0xFF9C7A, 0x8C1A10).strength(0.5, 0.3).life(10);
        }
        if (s.has(Mark.GLOW) && t % 4 == 0) {
            Motes.light(Cell.MOTE, around(who, tall, own ? 0.7 : 0.4)).with(who).fly(0, 0.025, 0).size(0.06, 0.01).tint(Hues.LIGHT.core(), Hues.LIGHT.body()).strength(0.85, 0.2).life(22);
        }
        if (s.has(Mark.FLEET) && who.position().distanceToSqr(who.xo, who.yo, who.zo) > 0.01) {
            Motes.light(Cell.WISP, around(who, 0.5, 0.25)).size(0.2, 0.36).roll(Spectacle.angle(), 0.06).tint(Hues.WIND.core(), Hues.WIND.ember()).strength(own ? 0.2 : 0.45, 0.15).life(12);
        }
        if (s.has(Mark.CALLED) && t % 3 == 0) {
            Hues h = who instanceof dev.dynasty.mod.magic.SpiritWolf ? Hues.SPIRIT : Hues.GRAVE;
            Motes.light(t % 2 == 0 ? Cell.WISP : Cell.MOTE, around(who, tall * 0.9, 0.35)).fly(0, 0.02, 0).drag(0.97).size(t % 2 == 0 ? 0.24 : 0.06, 0.03).roll(Spectacle.angle(), 0.05)
                    .tint(h.core(), h.ember()).strength(0.6, 0.2).life(20);
        }
    }

    private static Vec3 around(LivingEntity who, double tall, double wide) {
        double a = Spectacle.angle();
        double d = wide * (0.7 + 0.5 * Motes.random().nextDouble());
        return who.position().add(Math.cos(a) * d, 0.1 + tall * 0.9 * Motes.random().nextDouble(), Math.sin(a) * d);
    }

    /** A thin shell of light that turns around somebody. Whoever is inside sees only its foot. */
    private static void shell(LivingEntity who, Hues h, Vec3 floor, Vec3 mid, int t, double k, double strength, boolean own) {
        if (t % 8 == 0) {
            Motes.light(Cell.SIGNS, floor).with(who).flat().size(1.05 * k, 1.05 * k).roll(t * 0.02, 0.02).tint(h.core(), h.ember()).strength(0.5 * strength, 0.5).life(16);
            if (!own) {
                Motes.light(Cell.RING, mid).with(who).size(1.12 * k, 1.18 * k).tint(h.body(), h.ember()).strength(0.42 * strength, 0.5).life(16);
            }
        }
        if (!own && t % 2 == 0) {
            double a = t * 0.22;
            for (int i = 0; i < 2; i++, a += Math.PI) {
                Motes.light(Cell.WISP, mid.add(Math.cos(a) * 0.85 * k, Math.sin(t * 0.07 + i * 2) * 0.75 * k, Math.sin(a) * 0.85 * k)).with(who)
                        .fly(-Math.sin(a) * 0.05, 0, Math.cos(a) * 0.05).size(0.26 * k, 0.34 * k).roll(-a, 0).tint(h.core(), h.ember()).strength(0.45 * strength, 0.3).life(10);
            }
        }
    }
}
