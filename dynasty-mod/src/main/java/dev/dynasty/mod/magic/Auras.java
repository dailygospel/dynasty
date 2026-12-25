package dev.dynasty.mod.magic;

import dev.dynasty.combat.DamageType;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** What magic and wounds have laid on somebody for a while: wards, stone skin, mirrors, bleeding. Gone with the body; a fight is not worth saving. */
public final class Auras {
    /** Ticks for which a wound bleeds, and between two drops of it. */
    private static final int BLEEDING = 120;
    private static final int DROP = 10;
    /** Ticks for which healing goes on. */
    private static final int GLOW = 160;
    /** Ticks for which somebody who was laid bare stays so. */
    private static final int BARE = 120;
    /** The most a ward can hold, whoever adds to it. */
    private static final double MOST = 400;
    private static final Identifier STRIDE = DynastyMod.id("stride");

    private static final AttachmentType<Auras> AURAS = AttachmentRegistry.create(DynastyMod.id("auras"));
    /** Everybody on whom something lies. */
    private static final Set<LivingEntity> TOUCHED = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    private final LivingEntity body;
    /** Ticks left of each mark. */
    private final Map<AuraState.Mark, Integer> marks = new EnumMap<>(AuraState.Mark.class);
    private AuraState sent;
    private double ward;
    private double full;
    private int wardLeft;
    private double stone;
    private double slow;
    private double fleet;
    private double bare;
    private double blood;
    private LivingEntity cutter;
    private double glow;
    private int clear;
    private double stride;

    private Auras(LivingEntity body) {
        this.body = body;
    }

    /** Registers payloads and hooks. */
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(AuraState.TYPE, AuraState.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.tickRateManager().runsNormally()) {
                for (LivingEntity who : List.copyOf(TOUCHED)) {
                    if (who.isRemoved() || !who.isAlive() || !on(who).tick()) {
                        TOUCHED.remove(who);
                    }
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> TOUCHED.clear());
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            Auras a = entity instanceof LivingEntity ? entity.getAttached(AURAS) : null;
            if (a != null && a.sent != null && !a.sent.isPlain()) {
                ServerPlayNetworking.send(player, a.sent);
            }
        });
    }

    /**
     * @param who anybody, on the server
     * @return what lies on them, and what can be laid on them
     */
    public static Auras on(LivingEntity who) {
        return who.getAttachedOrCreate(AURAS, () -> new Auras(who));
    }

    // ---- laying it on

    private void mark(AuraState.Mark mark, int ticks) {
        marks.merge(mark, ticks, Math::max);
        TOUCHED.add(body);
    }

    /**
     * Something takes blows in their stead. The stronger of two wards stays.
     *
     * @param points points of harm it takes
     * @param ticks how long it lasts
     */
    public void ward(double points, int ticks) {
        if (points >= ward) {
            ward = Math.min(MOST, points);
            full = ward;
        }
        wardLeft = Math.max(wardLeft, ticks);
        TOUCHED.add(body);
    }

    /**
     * Adds to whatever ward there is.
     *
     * @param points points of harm
     * @param most points it may have at the most by these means
     * @param ticks how long it lasts at least
     */
    public void thicken(double points, double most, int ticks) {
        if (points > 0 && ward < most) {
            ward(Math.min(most, ward + points), ticks);
        }
    }

    /**
     * @param share share of harm that is stopped
     * @param slowed share of speed lost
     * @param ticks how long
     */
    public void stone(double share, double slowed, int ticks) {
        stone = share;
        slow = slowed;
        mark(AuraState.Mark.STONE, ticks);
    }

    /** @param ticks for how long missiles fly back */
    public void mirror(int ticks) {
        mark(AuraState.Mark.MIRROR, ticks);
    }

    /**
     * @param share share of speed gained
     * @param ticks how long
     */
    public void fleet(double share, int ticks) {
        if (share > 0) {
            fleet = share;
            mark(AuraState.Mark.FLEET, ticks);
        }
    }

    /**
     * @param share how much more harm they take from everybody
     */
    public void bare(double share) {
        if (share > 0 && clear <= 0) {
            bare = Math.max(marks.containsKey(AuraState.Mark.BARE) ? bare : 0, share);
            mark(AuraState.Mark.BARE, BARE);
        }
    }

    /**
     * Opens a wound that goes on bleeding. Wounds add up, but nobody bleeds more than twice as much as from the last one.
     *
     * @param points points of harm it does in the end
     * @param by whom they have to thank for it
     */
    public void bleed(double points, LivingEntity by) {
        if (points > 0 && clear <= 0) {
            blood = Math.min(2 * points, blood + points);
            cutter = by;
            marks.remove(AuraState.Mark.BLEEDING);
            mark(AuraState.Mark.BLEEDING, BLEEDING);
        }
    }

    /** @param points points of health regained by and by */
    public void glow(double points) {
        if (points > 0) {
            glow = Math.max(glow, points);
            marks.remove(AuraState.Mark.GLOW);
            mark(AuraState.Mark.GLOW, GLOW);
        }
    }

    /** @param ticks for how long they stay, having been called */
    public void called(int ticks) {
        mark(AuraState.Mark.CALLED, ticks);
    }

    /**
     * Washes off everything bad, and keeps it off.
     *
     * @param ticks for how long nothing of the kind takes hold
     */
    public void cleanse(int ticks) {
        marks.remove(AuraState.Mark.BLEEDING);
        marks.remove(AuraState.Mark.BARE);
        blood = 0;
        clear = Math.max(clear, ticks);
        wash();
        TOUCHED.add(body);
    }

    private void wash() {
        body.clearFire();
        body.setTicksFrozen(0);
        for (MobEffectInstance e : List.copyOf(body.getActiveEffects())) {
            if (e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                body.removeEffect(e.getEffect());
            }
        }
    }

    // ---- what it does

    /**
     * @param mark one of them
     * @return whether it lies on them
     */
    public boolean has(AuraState.Mark mark) {
        return marks.containsKey(mark);
    }

    /** @return points of harm the ward still takes */
    public double ward() {
        return ward;
    }

    /** @return whether nothing bad takes hold of them just now */
    public boolean isClear() {
        return clear > 0;
    }

    /** @return multiplier for harm, before the ward is asked */
    public double exposure() {
        return (has(AuraState.Mark.BARE) ? 1 + bare : 1) * (has(AuraState.Mark.STONE) ? 1 - stone : 1);
    }

    /**
     * A blow reaches the ward.
     *
     * @param points points of harm
     * @param at where
     * @return what comes through
     */
    public double take(double points, Vec3 at) {
        if (ward <= 0 || points <= 0) {
            return points;
        }
        double taken = Math.min(ward, points);
        ward -= taken;
        ServerLevel level = (ServerLevel) body.level();
        boolean broken = ward <= 0;
        Magic.show(level, new SpellFx(SpellFx.Kind.WARD, "ward", body.getId(), broken ? body.getBoundingBox().getCenter() : at, broken ? 2 : 1));
        Magic.sound(level, at, broken ? DynastySounds.WARD_BREAK : DynastySounds.WARD, broken ? 1 : 0.7F);
        if (body instanceof ServerPlayer p && Heroes.of(p) instanceof Hero h && h.isMade()) {
            h.gifts().warded(taken, broken);
        }
        return points - taken;
    }

    /** @return whether there is anything left to look after */
    private boolean tick() {
        ServerLevel level = (ServerLevel) body.level();
        if (clear > 0 && --clear % 5 == 0) {
            wash();
        }
        if (wardLeft > 0 && --wardLeft == 0) {
            ward = 0;
        }
        Integer left = marks.get(AuraState.Mark.BLEEDING);
        if (left != null && left % DROP == 0) {
            double drop = blood / Math.max(1, left / DROP);
            blood -= drop;
            Combat.wound(level, body, cutter != null && !cutter.isRemoved() ? cutter : null, DamageType.SLASH, drop);
            if (!body.isAlive()) {
                return false;
            }
        }
        left = marks.get(AuraState.Mark.GLOW);
        if (left != null && left % DROP == 0) {
            double more = glow / Math.max(1, left / DROP);
            glow -= more;
            body.heal((float) (more / Combat.POINTS));
        }
        marks.replaceAll((m, t) -> t - 1);
        marks.values().removeIf(t -> t <= 0);
        stride();
        tell();
        return ward > 0 || clear > 0 || !marks.isEmpty();
    }

    /** Heavy or light feet. */
    private void stride() {
        double now = (has(AuraState.Mark.FLEET) ? fleet : 0) - (has(AuraState.Mark.STONE) ? slow : 0);
        var speed = body.getAttribute(Attributes.MOVEMENT_SPEED);
        if (now != stride && speed != null) {
            stride = now;
            speed.removeModifier(STRIDE);
            if (now != 0) {
                speed.addTransientModifier(new AttributeModifier(STRIDE, now, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }
    }

    private void tell() {
        int bits = 0;
        for (AuraState.Mark m : marks.keySet()) {
            bits |= 1 << m.ordinal();
        }
        AuraState now = new AuraState(body.getId(), full <= 0 ? 0 : (float) (ward / full), bits);
        if (now.equals(sent)) {
            return;
        }
        sent = now;
        for (ServerPlayer p : PlayerLookup.tracking(body)) {
            ServerPlayNetworking.send(p, now);
        }
        if (body instanceof ServerPlayer p) {
            ServerPlayNetworking.send(p, now);
        }
    }
}
