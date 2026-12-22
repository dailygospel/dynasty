package dev.dynasty.mod.entity;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.util.GeckoLibUtil;
import dev.dynasty.combat.Role;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.band.Bands;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import java.util.Set;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A person nobody plays. Holds real weapons, fights by the same rules as the player and is animated by the same clips.
 * Outlaws attack travellers and townsfolk on sight; everybody else only defends themselves.
 */
public final class HumanoidNpc extends PathfinderMob implements GeoEntity {
    /** Faces and clothes a role comes in. */
    public static final int LOOKS = 3;

    private static final Set<String> OUTLAWS = Set.of("cutthroat", "brute", "archer");
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final Role role;
    private int band = -1;

    HumanoidNpc(EntityType<HumanoidNpc> type, Level level, Role role) {
        super(type, level);
        this.role = role;
        moveControl = new Footwork(this);
        // Goals are registered by the super constructor, before the role is known.
        if (!level.isClientSide()) {
            targets();
            dress();
            entityData.set(LOOK, random.nextInt(LOOKS));
        }
    }

    static AttributeSupplier.Builder attributes(Role role) {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, role.health() / Combat.POINTS)
                .add(Attributes.MOVEMENT_SPEED, role.speed())
                .add(Attributes.KNOCKBACK_RESISTANCE, role.size() > 1.04 ? 0.35 : 0)
                .add(Attributes.FOLLOW_RANGE, role.weapon().type() == WeaponClass.BOW ? 28 : 22);
    }

    private void dress() {
        if (role.weapon().type() != WeaponClass.UNARMED) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get(role.weapon().id())));
            setDropChance(EquipmentSlot.MAINHAND, 0.12F);
        }
        role.shield().ifPresent(s -> {
            setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(DynastyItems.get(s)));
            setDropChance(EquipmentSlot.OFFHAND, 0.1F);
        });
    }

    // ---- mind

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new FightGoal(this));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.55));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 9));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    private void targets() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        if (isOutlaw()) {
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
            targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, HumanoidNpc.class, 20, true, false, (t, l) -> isEnemy(t)));
        }
    }

    /** @return whether it lives by robbing others */
    public boolean isOutlaw() {
        return OUTLAWS.contains(role.id());
    }

    /**
     * @param other somebody
     * @return whether a blow may land on them: comrades are safe from each other's blades
     */
    public boolean isEnemy(LivingEntity other) {
        return !(other instanceof HumanoidNpc npc) || npc.isOutlaw() != isOutlaw();
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && isEnemy(target);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        Combat.of(this).tick();
    }

    // ---- body

    /** @return what kind of fighter it is */
    public Role role() {
        return role;
    }

    /** @return which of its faces it wears */
    public int look() {
        return entityData.get(LOOK);
    }

    /** @param look which face to wear */
    public void setLook(int look) {
        entityData.set(LOOK, Math.floorMod(look, LOOKS));
    }

    /** @param index the band it belongs to; its death is counted there */
    public void join(int index) {
        band = index;
        setPersistenceRequired();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (band >= 0 && level() instanceof ServerLevel level) {
            Bands.fallen(level, band);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (killedByPlayer && role.weapon().type() == WeaponClass.BOW) {
            spawnAtLocation(level, new ItemStack(DynastyItems.ARROW, 2 + random.nextInt(5)));
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return isOutlaw();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOOK, 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("look", look());
        out.putInt("band", band);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setLook(in.getIntOr("look", 0));
        band = in.getIntOr("band", -1);
    }

    // ---- GeckoLib draws the model; the poses come from the client's own animator, shared with the player

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
