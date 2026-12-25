package dev.dynasty.mod.saga;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Grade;
import dev.dynasty.combat.Outcome;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.BoundBlade;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Enchanted;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.AuraState;
import dev.dynasty.mod.magic.Auras;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.Sorcery;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.people.Retinue;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Moment;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.magic.Spell;
import java.util.Comparator;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** What a player's perks do in the middle of a fight. The numbers are in {@code perks.json}, and what follows from numbers alone is in the sheet. */
public final class Gifts {
    /** Blocks in which enemies count as being around somebody, and in which the ground shakes. */
    private static final double AROUND = 7;
    private static final double SHAKEN = 3;
    /** Blocks from which a blow comes at arm's length. */
    private static final double ARM = 4.5;
    /** Ticks after a dash in which a blow profits from it, and between two quakes. */
    private static final int DASHED = 30;
    private static final int STILL = 8;
    /** Ticks until somebody can cheat death again. */
    private static final int SPENT = 3600;
    private static final int EVERY = 5;
    /** However hard somebody is, this much of a blow comes through. */
    private static final double LEAST = 0.25;
    /** Ticks after a leap in which a fall belongs to it. */
    private static final int AIRBORNE = 40;
    /** Ticks within which a second leap follows the first. */
    private static final int SPRING = 80;

    /** Blocks within which a stormbrand leaps on, and to how many. */
    private static final double SPREAD = 5;
    private static final int LEAPS = 2;
    /** Ticks for which a rimebrand slows, and a ward raised by a shield stays. */
    private static final int COLD = 30;
    private static final int SHIELDED = 160;
    /** Ticks between two looks at what somebody wears. */
    private static final int SLOWLY = 20;
    private static final Identifier STRIDE = DynastyMod.id("enchanted_stride");

    private final Hero hero;
    private double strode;
    private int quaked;
    private int defied = -SPENT;
    private int leapt = -AIRBORNE;
    private int spells;
    private double bound = 1;
    /** Whether the last leap was itself the free one that followed another, and whether the player has yet to come down from it. */
    private boolean sprung;
    private boolean airborne;

    Gifts(Hero hero) {
        this.hero = hero;
    }

    /**
     * @param b kind of gift
     * @return how much of it they have, by practice and by what they wear
     */
    double boon(Boon b) {
        return hero.sheet().boon(Campaign.rules(), b) + Enchanted.boon(me(), b);
    }

    private double boon(Boon b, Skill s) {
        return hero.sheet().boon(Campaign.rules(), b, s) + Enchanted.boon(me(), b);
    }

    private ServerPlayer me() {
        return hero.player();
    }

    /**
     * @param who anybody; may be null
     * @return their gifts; null if they are not a player who is somebody
     */
    public static Gifts of(LivingEntity who) {
        return who instanceof ServerPlayer p && Heroes.of(p) instanceof Hero h && h.isMade() ? h.gifts() : null;
    }

    // ---- giving

    /**
     * @param victim whom a blow is about to meet
     * @param blow the blow of a weapon
     * @param cause the player, or an arrow of theirs
     * @return the blow with everything they know about blows
     */
    public Blow sharpen(LivingEntity victim, Blow blow, Entity cause) {
        ServerPlayer p = me();
        Skill skill = skill(blow);
        int foes = Math.max(1, p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(AROUND), e -> Sorcery.isFoe(p, e)).size());
        double far = blow.missile() && cause != p ? cause.position().distanceTo(p.position()) : Moment.ARM;
        double more = hero.sheet().edge(Campaign.rules(), skill, new Moment(foes, victim.getHealth() / victim.getMaxHealth(), Combat.of(p).dashed(DASHED), far));
        if (Auras.on(p).has(AuraState.Mark.STONE)) {
            more += boon(Boon.STONE_FISTS);
        }
        if (!blow.missile() && BoundBlade.is(p.getMainHandItem())) {
            more *= bound;
        }
        if (Make.of(p.getMainHandItem()) != Grade.PLAIN) {
            more *= 1 + boon(Boon.TEMPER);
        }
        return new Blow(blow.damage().scaled(more), blow.poiseDamage() * (1 + boon(Boon.IMPACT, skill)), blow.guardDamage(), blow.heavy(), blow.missile(), blow.angle());
    }

    private Skill skill(Blow blow) {
        return blow.missile() ? Skill.ARCHERY : Hero.skill(Combat.of(me()).fighter().loadout().weapon().type());
    }

    /**
     * A blow or a spell of the player has landed.
     *
     * @param victim on whom
     * @param blow the blow, sharpened
     * @param points points of harm it did
     * @param school discipline of the spell; null for a weapon
     */
    public void landed(LivingEntity victim, Blow blow, double points, Skill school) {
        ServerPlayer p = me();
        ServerLevel level = (ServerLevel) p.level();
        boolean dead = !victim.isAlive();
        if (school != null) {
            if (!dead) {
                Auras.on(victim).bare(boon(Boon.EXPOSE, school));
                Auras.on(victim).bleed(boon(Boon.BLEED, school), p);
            }
            mana(boon(Boon.LEECH, school) + (dead ? boon(Boon.SIPHON, school) : 0));
            hero.practise(school, school == Skill.CONJURATION ? 0.35 : 1);
            return;
        }
        Skill skill = skill(blow);
        var fighter = Combat.of(p).fighter();
        fighter.refresh(boon(Boon.VIGOUR, skill) + (dead ? boon(Boon.GUSTO, skill) : 0));
        if (dead) {
            p.heal((float) (boon(Boon.HARVEST, skill) / Combat.POINTS));
        } else {
            double blood = boon(Boon.BLEED, skill);
            if (blood > 0) {
                Auras.on(victim).bleed(blood, p);
                Magic.show(level, new SpellFx(SpellFx.Kind.BLOOD, "", victim.getId(), victim.getBoundingBox().getCenter(), 1));
            }
            Auras.on(victim).bare(boon(Boon.EXPOSE, skill));
            double pin = blow.missile() ? boon(Boon.PIN, skill) : 0;
            if (pin > 0 && !Auras.on(victim).isClear()) {
                victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (int) (pin * 20), 2, false, false), p);
            }
        }
        double quake = blow.heavy() ? boon(Boon.QUAKE, skill) : 0;
        if (quake > 0 && p.tickCount - quaked > STILL) {
            quaked = p.tickCount;
            Vec3 at = victim.position().add(0, 0.2, 0);
            Sorcery.shock(level, p, at, SHAKEN, DamageType.BLUNT, points * quake);
            Magic.show(level, new SpellFx(SpellFx.Kind.LAND, "earthshape", -1, at, (float) SHAKEN));
            Magic.sound(level, at, DynastySounds.SLAM, 0.7F);
        }
        brand(level, victim, points);
        if (!blow.missile() && BoundBlade.is(p.getMainHandItem())) {
            mana(boon(Boon.SOUL));
            p.heal((float) (points * boon(Boon.DRAIN) / Combat.POINTS));
            hero.practise(Skill.CONJURATION, 0.4);
        }
    }

    /** What is worked into the weapon does its part. */
    private void brand(ServerLevel level, LivingEntity victim, double points) {
        ServerPlayer p = me();
        List<Enchanted.Mark> marks = Enchanted.blade(p);
        if (marks.isEmpty()) {
            return;
        }
        Vec3 at = victim.getBoundingBox().getCenter();
        for (Enchanted.Mark m : marks) {
            Magic.show(level, new SpellFx(SpellFx.Kind.BRAND, m.id(), victim.getId(), at, victim.getBbHeight() / 1.8F));
        }
        Magic.sound(level, at, switch (marks.getLast().id()) {
            case "emberbrand" -> DynastySounds.BRAND_FIRE;
            case "rimebrand" -> DynastySounds.BRAND_FROST;
            case "stormbrand" -> DynastySounds.BRAND_STORM;
            default -> DynastySounds.BRAND_LIGHT;
        }, 0.7F);
        mana(boon(Boon.INSIGHT));
        p.heal((float) (points * boon(Boon.THIRST) / Combat.POINTS));
        double storm = points * boon(Boon.STORM);
        if (storm > 0) {
            p.level().getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(SPREAD), e -> e != victim && Sorcery.isFoe(p, e)).stream()
                    .sorted(Comparator.comparingDouble(victim::distanceToSqr)).limit(LEAPS).forEach(e -> {
                        Magic.show(level, new SpellFx(SpellFx.Kind.ARC, "stormbrand", victim.getId(), e.getBoundingBox().getCenter(), 0.6F));
                        Combat.wound(level, e, p, DamageType.ARCANE, storm);
                    });
        }
        if (victim.isAlive() && boon(Boon.EMBER) > 0) {
            Combat.wound(level, victim, p, DamageType.FIRE, boon(Boon.EMBER));
        }
        if (victim.isAlive() && boon(Boon.RIME) > 0) {
            Combat.wound(level, victim, p, DamageType.FROST, boon(Boon.RIME));
            if (!Auras.on(victim).isClear()) {
                victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, COLD, 1, false, false), p);
            }
        }
    }

    private void mana(double points) {
        if (points > 0) {
            hero.saga().mana(Math.min(hero.sheet().maxMana(), hero.saga().mana() + points));
        }
    }

    // ---- taking

    /**
     * Whatever protects somebody, whether they are a player or walk with one.
     *
     * @param victim who is struck
     * @param points points of harm after armour
     * @param at where
     * @return what is left of it
     */
    public static double soften(LivingEntity victim, double points, Vec3 at) {
        if (points <= 0) {
            return points;
        }
        Auras a = Auras.on(victim);
        double k = a.exposure();
        Gifts own = of(victim);
        if (own != null) {
            k *= 1 - own.boon(Boon.HARDY);
            k *= a.ward() > 0 ? 1 - own.boon(Boon.SANCTUARY) : 1;
            k *= victim.getHealth() < victim.getMaxHealth() * Moment.FAILING ? 1 - own.boon(Boon.LAST_STAND) : 1;
        } else if (victim instanceof HumanoidNpc npc && npc.purpose() instanceof Retinue.Comrade c && npc.distanceTo(c.leader()) < 12) {
            Gifts leader = of(c.leader());
            k *= leader == null ? 1 : 1 - leader.boon(Boon.SHELTER);
        }
        return a.take(points * Math.max(LEAST, k), at);
    }

    /**
     * Somebody struck the player.
     *
     * @param attacker who; may be null
     * @param blow the blow
     * @param o what came of it
     */
    public void met(LivingEntity attacker, Blow blow, Outcome o) {
        ServerPlayer p = me();
        ServerLevel level = (ServerLevel) p.level();
        boolean guarded = o.result() == Outcome.Result.BLOCKED || o.result() == Outcome.Result.PERFECT_BLOCK;
        if (attacker != null && !blow.missile() && attacker.distanceTo(p) < ARM + attacker.getBbWidth()) {
            double thorns = guarded ? boon(Boon.THORNS, Skill.SHIELD) : Auras.on(p).has(AuraState.Mark.STONE) ? boon(Boon.THORNS, Skill.ALTERATION) : 0;
            if (thorns > 0) {
                Combat.wound(level, attacker, p, DamageType.PIERCE, thorns);
            }
        }
        if (o.result() == Outcome.Result.PERFECT_BLOCK) {
            p.heal((float) (boon(Boon.GUARDIAN) / Combat.POINTS));
            double aegis = boon(Boon.AEGIS);
            if (aegis > 0) {
                Auras.on(p).thicken(aegis, aegis, SHIELDED);
                Magic.show(level, new SpellFx(SpellFx.Kind.WRAP, "ward", p.getId(), p.position(), 1));
            }
            double loud = boon(Boon.CLAMOUR);
            if (loud > 0) {
                Vec3 mid = p.getBoundingBox().getCenter();
                for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(loud), e -> Sorcery.isFoe(p, e))) {
                    if (Combat.fights(e)) {
                        // Nobody can hold a shield against a noise.
                        Combat.of(e).fighter().receive(new Blow(Damage.NONE, 100, 0, true, false, 180));
                    }
                }
                Magic.show(level, new SpellFx(SpellFx.Kind.LAND, "ward", p.getId(), mid, (float) loud));
            }
        }
    }

    /**
     * The player's ward took a blow.
     *
     * @param points points of harm it took
     * @param broken whether it was the last one
     */
    public void warded(double points, boolean broken) {
        mana(points * boon(Boon.ABSORB));
        hero.practise(Skill.WARDING, points / 20);
        double back = broken ? boon(Boon.BACKLASH) : 0;
        if (back > 0) {
            Vec3 mid = me().getBoundingBox().getCenter();
            Sorcery.shock((ServerLevel) me().level(), me(), mid, SHAKEN, DamageType.ARCANE, back);
            Magic.show((ServerLevel) me().level(), new SpellFx(SpellFx.Kind.RUNE, "ward", me().getId(), mid, (float) SHAKEN));
        }
    }

    /** @return whether the player lives on although they should have died */
    public boolean defies() {
        double left = boon(Boon.DEFIANCE);
        ServerPlayer p = me();
        if (left <= 0 || p.tickCount - defied < SPENT) {
            return false;
        }
        defied = p.tickCount;
        p.setHealth((float) (left / Combat.POINTS));
        ServerLevel level = (ServerLevel) p.level();
        Magic.show(level, new SpellFx(SpellFx.Kind.RADIANCE, "radiant_burst", p.getId(), p.position(), 3));
        Magic.sound(level, p.position(), DynastySounds.cast("radiant_burst"), 1);
        hero.notice("triumph", dev.dynasty.mod.net.Line.of("dynasty.notice.defiance"), dev.dynasty.mod.net.Line.NONE);
        return true;
    }

    // ---- casting

    /**
     * @param spell what is about to be cast
     * @return the mana it takes this time
     */
    public double cost(Spell spell) {
        if (spell.school() == Skill.EVOCATION && boon(Boon.CRESCENDO) > 0 && (spells + 1) % EVERY == 0) {
            return 0;
        }
        if (spell.shape() == Spell.Shape.LEAP && boon(Boon.SPRING) > 0 && me().tickCount - leapt < SPRING && !sprung) {
            return 0;
        }
        return spell.cost(hero.sheet(), Campaign.rules()) * Math.max(LEAST, 1 - boon(Boon.CLARITY));
    }

    /**
     * @param spell what is being cast
     * @return how much stronger than written it is this time
     */
    public double power(Spell spell) {
        double power = spell.power(hero.sheet(), Campaign.rules());
        if (spell.school() == Skill.EVOCATION && ++spells % EVERY == 0) {
            power *= 1 + boon(Boon.CRESCENDO);
        }
        return power;
    }

    /** The player leaps. */
    public void leapt() {
        sprung = !sprung && me().tickCount - leapt < SPRING;
        leapt = me().tickCount;
        airborne = true;
    }

    /** @param power how strong the blade is that they have just called */
    public void bind(double power) {
        bound = power;
    }

    /** @return whether a fall does the player no harm just now */
    public boolean isLight() {
        return airborne || me().tickCount - leapt < AIRBORNE && !sprung || boon(Boon.FEATHER) > 0;
    }

    /** What gear does by itself. */
    private void settle(ServerPlayer p) {
        double renewal = boon(Boon.RENEWAL);
        if (renewal > 0 && Auras.on(p).ward() < renewal && !hero.isInDanger()) {
            Auras.on(p).thicken(renewal, renewal, SLOWLY * 30);
        } else if (renewal > 0 && Auras.on(p).ward() > 0 && Auras.on(p).ward() <= renewal) {
            // It lasts as long as the suit is worn.
            Auras.on(p).ward(0, SLOWLY * 30);
        }
        double stride = boon(Boon.STRIDE);
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && Math.abs(stride - strode) > 1e-6) {
            strode = stride;
            speed.removeModifier(STRIDE);
            if (stride > 0) {
                speed.addTransientModifier(new AttributeModifier(STRIDE, stride, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }
    }

    /** Looks whether a leap has come to its end. */
    void tick() {
        ServerPlayer p = me();
        if (p.tickCount % SLOWLY == 3) {
            settle(p);
        }
        int since = p.tickCount - leapt;
        if (airborne && since > 4 && (p.onGround() || p.isInWater())) {
            airborne = false;
            double shock = boon(Boon.SHOCK);
            ServerLevel level = (ServerLevel) p.level();
            if (shock > 0) {
                Sorcery.shock(level, p, p.position().add(0, 0.3, 0), SHAKEN, DamageType.BLUNT, shock);
                Magic.sound(level, p.position(), DynastySounds.SLAM, 0.8F);
            }
            Magic.show(level, new SpellFx(SpellFx.Kind.LAND, "leap", p.getId(), p.position(), shock > 0 ? (float) SHAKEN : 1.2F));
        }
    }
}
