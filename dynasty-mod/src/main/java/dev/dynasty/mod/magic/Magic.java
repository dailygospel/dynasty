package dev.dynasty.mod.magic;

import dev.dynasty.combat.Casting;
import dev.dynasty.combat.anim.Clip;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.people.Retinue;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.magic.Spell;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Turns gestures into spells; what those do that throw nothing is up to {@link Sorcery}. */
public final class Magic {
    /** The blow of a bell that runs along the ground; not a spell anybody could learn. */
    public static final String WAVE = "wave";
    /** What a spell teaches that nobody needed, as a share of what it teaches in a fight. */
    private static final double IDLE = 0.2;
    private static final Map<String, Casting> CASTINGS = new HashMap<>();

    private Magic() {
    }

    /** Registers payloads. */
    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(SpellFx.TYPE, SpellFx.CODEC);
        Auras.register();
    }

    /**
     * @param spell spell id
     * @return its gesture and timing
     */
    public static Casting casting(String spell) {
        return CASTINGS.computeIfAbsent(spell, id -> {
            Map<String, Clip> clips = Combat.content().rules().clips();
            if (id.equals(WAVE)) {
                return Casting.of(id, clips.get("cast_wave"), 0);
            }
            Spell s = Campaign.rules().spells().get(id);
            return Casting.of(id, clips.get(s.gesture()), s.pace());
        });
    }

    /**
     * A spell leaves the hand.
     *
     * @param level level
     * @param caster who casts
     * @param id spell id
     */
    public static void release(ServerLevel level, LivingEntity caster, String id) {
        if (id.equals(WAVE)) {
            return;
        }
        Spell spell = Campaign.rules().spells().get(id);
        Vec3 look = caster.getLookAngle();
        Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
        // The left hand casts; the right one holds the weapon.
        Vec3 hand = caster.getEyePosition().add(look.scale(0.7)).subtract(side.scale(0.22)).subtract(0, 0.22, 0);
        if (caster instanceof ServerPlayer p) {
            release(level, Heroes.of(p), spell, hand);
            return;
        }
        double power = caster instanceof HumanoidNpc npc && npc.role().size() > 1.2 ? 0.8 : 0.55;
        leave(level, caster, id, hand);
        if (spell.shape() == Spell.Shape.BOLT) {
            level.addFreshEntity(SpellBolt.cast(level, caster, spell, hand, power, 1));
        } else if (spell.shape() == Spell.Shape.MEND) {
            double points = spell.measure("heal") * power;
            if (caster instanceof HumanoidNpc npc && npc.purpose() instanceof Retinue.Comrade c) {
                // A healer in the company looks after whoever needs it most.
                c.hero().company().worst(12).ifPresent(w -> mend(level, w, points, id));
            } else {
                mend(level, caster, points, id);
            }
        }
    }

    private static void release(ServerLevel level, Hero hero, Spell spell, Vec3 hand) {
        if (hero == null || !hero.isMade()) {
            return;
        }
        Sorcery.Work work = hero.canAfford(spell) ? Sorcery.prepare(level, hero, spell, hand) : null;
        if (work == null || !hero.spend(spell)) {
            sound(level, hero.player().position(), DynastySounds.FIZZLE, 0.7F);
            return;
        }
        leave(level, hero.player(), spell.id(), hand);
        double learnt = work.run(hero.gifts().power(spell));
        if (learnt > 0) {
            hero.practise(spell.school(), learnt * (spell.shape().isIdle() && !hero.isInDanger() ? IDLE : 1));
        }
    }

    private static void leave(ServerLevel level, LivingEntity caster, String id, Vec3 hand) {
        show(level, new SpellFx(SpellFx.Kind.RELEASE, id, caster.getId(), hand, 1));
        sound(level, hand, DynastySounds.cast(id), 1);
    }

    static void mend(ServerLevel level, LivingEntity who, double points, String id) {
        who.heal((float) (points / Combat.POINTS));
        who.clearFire();
        show(level, new SpellFx(SpellFx.Kind.HEAL, id, who.getId(), who.position(), 1));
    }

    /**
     * Shows something to everybody who could see it.
     *
     * @param level level
     * @param fx what
     */
    public static void show(ServerLevel level, SpellFx fx) {
        show(level, fx, 80);
    }

    /**
     * Shows something that can be seen from far away.
     *
     * @param level level
     * @param fx what
     * @param distance blocks from which it is seen
     */
    public static void show(ServerLevel level, SpellFx fx, double distance) {
        for (ServerPlayer p : PlayerLookup.around(level, fx.at(), distance)) {
            ServerPlayNetworking.send(p, fx);
        }
    }

    /**
     * Lets something be heard, a little different every time.
     *
     * @param level level
     * @param at where
     * @param sound what
     * @param volume how loud; above 1 it carries further
     */
    public static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume) {
        level.playSound(null, at.x, at.y, at.z, sound, net.minecraft.sounds.SoundSource.PLAYERS, volume, 0.94F + level.getRandom().nextFloat() * 0.12F);
    }
}
