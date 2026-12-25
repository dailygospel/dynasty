package dev.dynasty.mod.magic;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.vault.VaultDirector;
import dev.dynasty.rpg.magic.Spell;
import java.util.Map;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A sign on the ground: a rune that waits for a foot, or the mark on which a star is about to fall. */
public final class SpellSign extends Entity {
    private static final EntityDataAccessor<String> SPELL = SynchedEntityData.defineId(SpellSign.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(SpellSign.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(SpellSign.class, EntityDataSerializers.INT);
    /** Ticks a rune needs before it can burst, and blocks from its middle at which a foot is on it. */
    private static final int WAKES = 12;
    private static final double STEP = 1.15;
    /** Share of the harm that is left at the very edge. */
    private static final double EDGE = 0.45;

    private LivingEntity caster;
    private double power = 1;

    /**
     * @param type entity type
     * @param level level
     */
    public SpellSign(EntityType<? extends SpellSign> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static SpellSign write(ServerLevel level, LivingEntity caster, Spell spell, Vec3 at, double power, double radius, int life) {
        SpellSign s = new SpellSign(DynastyEntities.SIGN, level);
        s.entityData.set(SPELL, spell.id());
        s.entityData.set(RADIUS, (float) radius);
        s.entityData.set(LIFE, life);
        s.caster = caster;
        s.power = power;
        s.setPos(at);
        level.addFreshEntity(s);
        return s;
    }

    /** @return which spell wrote it; empty for a moment until the client has heard */
    public String spell() {
        return entityData.get(SPELL);
    }

    /** @return blocks around it that it reaches */
    public float radius() {
        return entityData.get(RADIUS);
    }

    /** @return ticks it lasts from first to last */
    public int life() {
        return entityData.get(LIFE);
    }

    /** @return whether it waits for somebody, and does not simply happen */
    public boolean isRune() {
        Spell s = Campaign.rules().spells().get(spell());
        return s != null && s.shape() == Spell.Shape.RUNE;
    }

    /** @return who wrote it */
    LivingEntity caster() {
        return caster;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (caster == null || caster.isRemoved() || caster.level() != level) {
            discard();
            return;
        }
        if (isRune()) {
            if (tickCount > life()) {
                discard();
            } else if (tickCount > WAKES && tickCount % 2 == 0 && !near(level, STEP).isEmpty()) {
                burst(level);
            }
        } else if (tickCount >= life()) {
            burst(level);
        }
    }

    private java.util.List<LivingEntity> near(ServerLevel level, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(radius, 2.2, radius),
                e -> e.isAlive() && Sorcery.isFoe(caster, e) && Math.hypot(e.getX() - getX(), e.getZ() - getZ()) < radius + e.getBbWidth() / 2);
    }

    private void burst(ServerLevel level) {
        Spell spell = Campaign.rules().spells().get(spell());
        boolean star = !isRune();
        discard();
        Vec3 at = position().add(0, 0.2, 0);
        for (LivingEntity e : near(level, radius())) {
            double off = Math.min(1, Math.hypot(e.getX() - getX(), e.getZ() - getZ()) / radius());
            double share = 1 - (1 - EDGE) * off * off;
            Map<DamageType, Double> harm = star ? Map.of(DamageType.FIRE, 0.6 * spell.measure("harm") * power * share, DamageType.ARCANE, 0.4 * spell.measure("harm") * power * share)
                    : Map.of(DamageType.ARCANE, spell.measure("harm") * power * share);
            Combat.strike(e, new Blow(new Damage(harm), spell.measure("poise") * share, 60 * share, true, false, Combat.angle(e, at)), caster, this, e.getBoundingBox().getCenter(), spell.school());
            if (star) {
                e.igniteForSeconds(3);
            }
        }
        VaultDirector.struck(level, at, radius());
        Magic.show(level, new SpellFx(star ? SpellFx.Kind.STAR : SpellFx.Kind.RUNE, spell.id(), -1, at, radius()));
        Magic.sound(level, at, DynastySounds.impact(spell.id()), star ? 3 : 1.4F);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(SPELL, "");
        data.define(RADIUS, 1F);
        data.define(LIFE, 20);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
    }
}
