package dev.dynasty.mod.magic;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.Outcome;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.vault.VaultDirector;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.magic.Spell;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A spell in flight: a ball of fire or a spear of ice, as its spell says. */
public final class SpellBolt extends Projectile {
    private static final EntityDataAccessor<String> SPELL = SynchedEntityData.defineId(SpellBolt.class, EntityDataSerializers.STRING);
    /** How near it has to pass. */
    private static final float WIDTH = 0.2F;

    private final Set<Entity> met = new HashSet<>();
    private double power = 1;
    private double reach = 1;
    private double flown;

    /**
     * @param type entity type
     * @param level level
     */
    public SpellBolt(EntityType<? extends SpellBolt> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    static SpellBolt cast(ServerLevel level, LivingEntity caster, Spell spell, Vec3 from, double power, double reach) {
        SpellBolt b = new SpellBolt(DynastyEntities.BOLT, level);
        b.entityData.set(SPELL, spell.id());
        b.setOwner(caster);
        b.power = power;
        b.reach = reach;
        b.setPos(from);
        // Hands are beside the eyes, so the bolt flies towards what the eyes look at: somebody, or else what stands behind.
        Vec3 look = caster.getLookAngle();
        Vec3 eye = caster.getEyePosition();
        Vec3 wall = level.clip(new ClipContext(eye, eye.add(look.scale(32)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getLocation();
        EntityHitResult who = ProjectileUtil.getEntityHitResult(level, b, eye, wall, new AABB(eye, wall).inflate(1), b::canHitEntity, 0);
        Vec3 way = who != null ? who.getLocation().add(look.scale(0.2)).subtract(from) : wall.subtract(from);
        // Nobody bends their arm for a wall in front of their nose.
        way = way.dot(look) < (who != null ? 0.3 : 3) ? look : way.normalize();
        b.setDeltaMovement(way.scale(spell.bolt().orElseThrow().speed()));
        b.turn(way);
        return b;
    }

    private void turn(Vec3 way) {
        setYRot((float) Math.toDegrees(Math.atan2(way.x, way.z)));
        setXRot((float) Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z))));
        yRotO = getYRot();
        xRotO = getXRot();
    }

    /** @return what it is made of; empty for a moment until the client has heard */
    public String spell() {
        return entityData.get(SPELL);
    }

    private Spell.Bolt rules() {
        Spell s = Campaign.rules().spells().get(spell());
        return s == null ? null : s.bolt().orElse(null);
    }

    @Override
    public void tick() {
        super.tick();
        Spell.Bolt rules = rules();
        if (rules == null) {
            if (!level().isClientSide()) {
                discard();
            }
            return;
        }
        Vec3 v = getDeltaMovement();
        if (level() instanceof ServerLevel level) {
            HitResult hit = ahead(level, v);
            if (hit instanceof EntityHitResult e) {
                meet(level, rules, e);
            } else if (hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
                burst(level, rules, b.getLocation(), null);
            }
            if (isRemoved()) {
                return;
            }
            // It may have been turned back.
            v = getDeltaMovement();
            flown += v.length();
            if (flown > rules.range() * reach) {
                discard();
                return;
            }
        }
        setPos(position().add(v));
        setDeltaMovement(v.x, v.y - rules.drop(), v.z);
    }

    /** What the bolt meets during this tick. Whoever it is already inside counts as well, because a ray that starts inside a body finds nothing. */
    private HitResult ahead(ServerLevel level, Vec3 v) {
        Vec3 from = position();
        BlockHitResult wall = level.clipIncludingBorder(new ClipContext(from, from.add(v), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        AABB way = getBoundingBox().expandTowards(v).inflate(1);
        for (Entity e : level.getEntities(this, way, this::canHitEntity)) {
            if (e.getBoundingBox().inflate(WIDTH).contains(from)) {
                return new EntityHitResult(e, from);
            }
        }
        EntityHitResult who = ProjectileUtil.getEntityHitResult(level, this, from, wall.getLocation(), way, this::canHitEntity, WIDTH);
        return who == null ? wall : who;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !met.contains(target) && target instanceof LivingEntity victim
                && (!(getOwner() instanceof LivingEntity caster) || Combat.mayStrike(caster, victim));
    }

    private void meet(ServerLevel level, Spell.Bolt rules, EntityHitResult hit) {
        LivingEntity victim = (LivingEntity) hit.getEntity();
        met.add(victim);
        Outcome o = harm(level, rules, victim, hit.getLocation(), 1);
        if (o.result() == Outcome.Result.EVADED) {
            return;
        }
        if (o.result() == Outcome.Result.PERFECT_BLOCK) {
            // Turned back the way it came, and it now belongs to whoever turned it.
            double speed = getDeltaMovement().length();
            boolean mirrored = Auras.on(victim).has(AuraState.Mark.MIRROR) && getOwner() != null && getOwner().isAlive();
            // A mirror finds whoever sent it; a shield only throws it off.
            setDeltaMovement(mirrored ? getOwner().getBoundingBox().getCenter().subtract(hit.getLocation()).normalize().scale(speed) : getDeltaMovement().scale(-0.8));
            setPos(hit.getLocation());
            turn(getDeltaMovement().normalize());
            setOwner(victim);
            met.clear();
            met.add(victim);
            return;
        }
        if (met.size() > rules.pierce() || o.result() != Outcome.Result.HIT) {
            burst(level, rules, hit.getLocation(), victim);
        } else {
            Magic.show(level, new SpellFx(SpellFx.Kind.IMPACT, spell(), victim.getId(), hit.getLocation(), 0.6F));
            Magic.sound(level, hit.getLocation(), DynastySounds.impact(spell()), 0.8F);
        }
    }

    private Outcome harm(ServerLevel level, Spell.Bolt rules, LivingEntity victim, Vec3 at, double share) {
        LivingEntity caster = getOwner() instanceof LivingEntity l ? l : null;
        Hero hero = caster instanceof ServerPlayer p ? Heroes.of(p) : null;
        double boost = hero != null && rules.chill() > 0 && victim.hasEffect(MobEffects.SLOWNESS)
                ? 1 + hero.sheet().boon(Campaign.rules(), Boon.SHATTER) : 1;
        double harm = rules.harm() * power * boost * share;
        Vec3 from = victim.position().subtract(getDeltaMovement());
        Outcome o = Combat.strike(victim, new Blow(new Damage(Map.of(rules.type(), harm)), rules.poise() * share, rules.guard() * share, false, true,
                Combat.angle(victim, from)), caster, this, at, Skill.EVOCATION);
        if ((o.result() == Outcome.Result.HIT || o.result() == Outcome.Result.GUARD_BROKEN) && !Auras.on(victim).isClear()) {
            if (rules.burning() > 0) {
                victim.igniteForSeconds((float) (rules.burning() * (hero == null ? 1 : 1 + hero.sheet().boon(Campaign.rules(), Boon.KINDLING))));
            }
            if (rules.chill() > 0) {
                victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (int) (rules.chill() * 20 * (hero == null ? 1 : 1 + hero.sheet().boon(Campaign.rules(), Boon.CHILLING))), 2, false, false), caster);
                victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), (int) (rules.chill() * 40)));
            }
        }
        return o;
    }

    private void burst(ServerLevel level, Spell.Bolt rules, Vec3 at, LivingEntity first) {
        if (rules.burst() > 0) {
            // A little way back, or it would burst inside the wall it has met.
            Vec3 before = at.subtract(getDeltaMovement().normalize().scale(0.3));
            for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().move(at.subtract(position())).inflate(rules.burst()))) {
                if (near != first && near != getOwner() && !met.contains(near) && near.isAlive() && reaches(level, before, near)
                        && (!(getOwner() instanceof LivingEntity caster) || Combat.mayStrike(caster, near))) {
                    met.add(near);
                    harm(level, rules, near, near.getBoundingBox().getCenter(), 0.5);
                }
            }
        }
        VaultDirector.struck(level, at, Math.max(1, rules.burst()));
        Magic.show(level, new SpellFx(SpellFx.Kind.IMPACT, spell(), first == null ? -1 : first.getId(), at, (float) Math.max(1, rules.burst())));
        Magic.sound(level, at, DynastySounds.impact(spell()), 1.3F);
        discard();
    }

    /** Whether fire gets from one place to somebody: not through a wall, but over one that only hides their feet. */
    private boolean reaches(ServerLevel level, Vec3 from, LivingEntity who) {
        for (Vec3 to : new Vec3[] {who.getBoundingBox().getCenter(), who.getEyePosition()}) {
            if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(SPELL, "");
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }
}
