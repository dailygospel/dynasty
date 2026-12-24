package dev.dynasty.mod.entity;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Outcome;
import dev.dynasty.combat.Weapon;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.war.Battles;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** An arrow that flies like Minecraft's and hits by DYNASTY's rules: shields stop it, armour blunts it, a sharp eye turns it. */
public final class DynastyArrow extends AbstractArrow {
    /** Blocks per tick at full draw. */
    public static final double SPEED = 2.6;
    /** Share of its harm that an arrow keeps however far it flies. */
    private static final double FAINT = 0.5;

    private Blow blow;
    /** Blocks per tick at which it left the string. */
    private double fast;
    /** Whom it met without harm: somebody who dodged, or on a player's screen anybody at all until the server has spoken. It flies on past them. */
    private final IntSet past = new IntOpenHashSet(2);

    /**
     * @param type entity type
     * @param level level
     */
    public DynastyArrow(EntityType<? extends DynastyArrow> type, Level level) {
        super(type, level);
    }

    /**
     * Lets an arrow fly where somebody looks.
     *
     * @param level level
     * @param archer who shoots
     * @param bow the bow
     * @param power 0 to 1
     * @param spread degrees it may stray
     * @return the arrow, not yet in the world
     */
    public static DynastyArrow shoot(ServerLevel level, LivingEntity archer, Weapon bow, double power, double spread) {
        DynastyArrow a = new DynastyArrow(DynastyEntities.ARROW, level);
        a.setOwner(archer);
        a.setPos(archer.getX(), archer.getEyeY() - 0.1, archer.getZ());
        double force = 0.25 + 0.75 * power;
        a.blow = new Blow(bow.damage().scaled(force), 14 * force, 32 * force, false, true, 0);
        a.pickup = archer instanceof Player p && !p.hasInfiniteMaterials() ? Pickup.ALLOWED : Pickup.CREATIVE_ONLY;
        double sd = Math.toRadians(spread) / 2;
        Vec3 look = archer.getLookAngle();
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look);
        Vec3 v = look.add(side.scale(level.getRandom().nextGaussian() * sd)).add(up.scale(level.getRandom().nextGaussian() * sd));
        a.shoot(v.x, v.y, v.z, (float) (SPEED * (0.35 + 0.65 * power)), 0);
        a.fast = a.getDeltaMovement().length();
        return a;
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide()) {
            // Only the server knows whether this hurts. If it does the arrow is gone at once; if not it must not hang in the air.
            past.add(hit.getEntity().getId());
            return;
        }
        if (!(level() instanceof ServerLevel level) || !(hit.getEntity() instanceof LivingEntity victim) || blow == null) {
            return;
        }
        LivingEntity archer = getOwner() instanceof LivingEntity l ? l : null;
        Vec3 from = victim.position().subtract(getDeltaMovement());
        // The air takes the force out of a long shot.
        double left = fast <= 0 ? 1 : Math.clamp(getDeltaMovement().lengthSqr() / (fast * fast), FAINT, 1);
        Outcome o = Combat.strike(victim, Battles.tempered(archer, victim,
                new Blow(blow.damage().scaled(left), blow.poiseDamage() * left, blow.guardDamage() * left, false, true, Combat.angle(victim, from)), null), archer, this, hit.getLocation());
        switch (o.result()) {
            case PERFECT_BLOCK -> deflect(ProjectileDeflection.REVERSE, victim, null, false, 0.35);
            case EVADED -> past.add(victim.getId());
            case HIT, GUARD_BROKEN -> {
                victim.setArrowCount(victim.getArrowCount() + 1);
                discard();
            }
            case BLOCKED -> {
                if (pickup == Pickup.ALLOWED) {
                    spawnAtLocation(level, getPickupItem());
                }
                discard();
            }
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !past.contains(target.getId()) && !(!level().isClientSide() && getOwner() instanceof LivingEntity archer && target instanceof LivingEntity l && !Combat.mayStrike(archer, l));
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return DynastySounds.ARROW_HIT;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(DynastyItems.ARROW);
    }
}
