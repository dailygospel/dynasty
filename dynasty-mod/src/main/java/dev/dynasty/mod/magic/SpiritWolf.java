package dev.dynasty.mod.magic;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Outcome;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.rpg.character.Skill;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The spirit of a wolf. It fights for whoever called it, and goes when its time is over or they do. */
public final class SpiritWolf extends Wolf {
    private static final double BITE = 14;
    private static final double SIGHT = 16;

    private double harm = BITE;
    private int stays = 200;

    /**
     * @param type entity type
     * @param level level
     */
    public SpiritWolf(EntityType<? extends SpiritWolf> type, Level level) {
        super(type, level);
    }

    /** @return what a wolf of this kind can do */
    public static AttributeSupplier.Builder attributes() {
        return Wolf.createAttributes().add(Attributes.MOVEMENT_SPEED, 0.36).add(Attributes.FOLLOW_RANGE, 28).add(Attributes.STEP_HEIGHT, 1.05);
    }

    /**
     * Binds it to somebody.
     *
     * @param caller who called it
     * @param health points of health
     * @param bite points of harm
     * @param ticks how long it stays
     */
    void serve(ServerPlayer caller, double health, double bite, int ticks) {
        // Not by taming it, which is for wolves of flesh and earns an advancement.
        setTame(true, false);
        setOwner(caller);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health / Combat.POINTS);
        setHealth(getMaxHealth());
        harm = bite;
        stays = ticks;
        setPersistenceRequired();
        Auras.on(this).called(ticks);
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 8, true, false,
                (t, l) -> getOwner() instanceof LivingEntity o && t.distanceTo(o) < SIGHT && Sorcery.isFoe(o, t)));
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level && isAlive()) {
            LivingEntity owner = getOwner();
            if (--stays <= 0 || owner == null || !owner.isAlive() || owner.level() != level) {
                part(level);
            }
        }
    }

    /** It goes back to where it came from. */
    void part(ServerLevel level) {
        if (!isRemoved()) {
            Sorcery.parted(level, this, getOwner());
            discard();
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (!(target instanceof LivingEntity victim)) {
            return false;
        }
        LivingEntity owner = getOwner();
        Blow bite = new Blow(new Damage(Map.of(DamageType.ARCANE, harm)), 14, 18, false, false, Combat.angle(victim, position()));
        Outcome o = Combat.strike(victim, bite, owner == null ? this : owner, this, victim.getBoundingBox().getCenter(), Skill.CONJURATION);
        Magic.sound(level, position(), DynastySounds.impact("wolf_spirit"), 0.6F);
        return o.result() == Outcome.Result.HIT;
    }

    @Override
    public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
        return Sorcery.isFoe(owner, target);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level) {
            part(level);
        }
    }

    /** Nobody feeds it, dyes its collar or tells it to sit. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
