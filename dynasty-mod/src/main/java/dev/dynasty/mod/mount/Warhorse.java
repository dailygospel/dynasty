package dev.dynasty.mod.mount;

import dev.dynasty.combat.mounted.Breed;
import dev.dynasty.combat.mounted.Gallop;
import dev.dynasty.combat.mounted.Impact;
import dev.dynasty.combat.mounted.Steed;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.WornGround;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A horse bred for war. It gathers speed over many strides and cannot turn on the spot at a gallop; whoever rides asks,
 * and the horse decides how soon. Players and soldiers ride by the same rules, see {@link Gallop}.
 */
public final class Warhorse extends PathfinderMob implements PlayerRideableJumping {
    /** How many coats horses come in. */
    public static final int COATS = 8;
    private static final EntityDataAccessor<Integer> COAT = SynchedEntityData.defineId(Warhorse.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> COLOURS = SynchedEntityData.defineId(Warhorse.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> BREED = SynchedEntityData.defineId(Warhorse.class, EntityDataSerializers.INT);
    private static final double LEAP = 0.52;
    /** Blocks per tick at which it climbs out of a river, or up a bank for want of a better way. */
    private static final double CLAMBER = 0.42;
    /** Ticks a horse lies before it is gone. */
    private static final int LIES = 240;
    /** Ticks without a rider after which a horse that belongs to nobody looks for a way out. */
    private static final int LOOSE = 60;

    private final Steed kind;
    /** What a horse that belongs to nobody thinks of people; null for one that is broken in. */
    private final Wildness wildness = Horses.isWild(getType()) ? new Wildness(this) : null;
    /** This very horse. Its rider's own game moves it, and has to know too. */
    private Steed steed;
    /** Blocks per tick along its own heading. */
    private double gait;
    private double turned;
    private boolean driven;
    private boolean leaping;
    private boolean clambering;
    private double lastX;
    private double lastZ;
    /** Column it last left a hoofprint in. */
    private long tread = Long.MIN_VALUE;
    private int alone;
    private Player owner;
    private double stride;

    /**
     * @param type entity type
     * @param level level
     * @param steed what kind of horse
     */
    public Warhorse(EntityType<Warhorse> type, Level level, Steed steed) {
        super(type, level);
        kind = steed;
        this.steed = steed;
        if (!level.isClientSide()) {
            entityData.set(COAT, random.nextInt(COATS));
        }
    }

    /**
     * @param steed kind of horse
     * @return its attributes
     */
    public static AttributeSupplier.Builder attributes(Steed steed) {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, steed.health() / Combat.POINTS)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.STEP_HEIGHT, 1.2)
                .add(Attributes.SAFE_FALL_DISTANCE, 6)
                .add(Attributes.FOLLOW_RANGE, 24)
                .add(Attributes.TEMPT_RANGE, 12);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        if (Horses.isWild(getType())) {
            goalSelector.addGoal(1, new PanicGoal(this, 2));
            goalSelector.addGoal(2, new TemptGoal(this, 0.9, s -> Wildness.likes(s) > 0, false));
            goalSelector.addGoal(3, new AvoidEntityGoal<>(this, Player.class, 11, 1.3, 2, p -> wildness.shuns(p)));
            goalSelector.addGoal(4, new HerdGoal(this));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        }
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    // ---- who it is

    /** @return what it can do; its id is that of its kind */
    public Steed steed() {
        return steed;
    }

    /** @return whether it belongs to nobody and roams the land */
    public boolean isWild() {
        return wildness != null;
    }

    /** @return what it thinks of people; null for a horse that is broken in */
    public Wildness wildness() {
        return wildness;
    }

    /** @return number of its coat */
    public int coat() {
        return Math.floorMod(entityData.get(COAT), COATS);
    }

    /** @param coat number of its coat */
    public void setCoat(int coat) {
        entityData.set(COAT, coat);
    }

    /** @return what sets it apart from others of its kind */
    public Breed breed() {
        return Breed.unpacked(entityData.get(BREED));
    }

    /** @param breed what sets it apart from others of its kind */
    public void setBreed(Breed breed) {
        entityData.set(BREED, breed.packed());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(steed.health() / Combat.POINTS);
        setHealth(getMaxHealth());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> what) {
        super.onSyncedDataUpdated(what);
        if (BREED.equals(what)) {
            steed = breed().of(kind);
        }
    }

    /** @return culture whose colours it wears; empty for plain leather */
    public String colours() {
        return entityData.get(COLOURS);
    }

    /** @param culture culture whose colours it wears, without namespace; empty for plain leather */
    public void setColours(String culture) {
        entityData.set(COLOURS, culture);
    }

    /** @param who whose horse it is, so that it waits for them; null for nobody's */
    public void setOwner(Player who) {
        owner = who;
    }

    /** @return whose horse it is; null if nobody plays them */
    public Player owner() {
        return owner;
    }

    /** @return whoever sits on it; null if nobody does */
    public LivingEntity rider() {
        return getFirstPassenger() instanceof LivingEntity l ? l : null;
    }

    /** @return blocks per tick it makes along its own heading */
    public double gait() {
        return gait;
    }

    // ---- how it moves

    /**
     * Lets a soldier's horse run for this tick.
     *
     * @param heading where it looks, degrees
     * @param speed blocks per tick
     */
    public void drive(double heading, double speed) {
        driven = true;
        turned = Math.IEEEremainder(heading - getYRot(), 360);
        setYRot((float) heading);
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
        gait = speed;
    }

    /** Lets it jump in this tick, if it stands. */
    void leap() {
        leaping = true;
    }

    /** Lets a soldier's horse climb up whatever is before it in this tick, where it finds no other way. */
    public void clamber() {
        clambering = true;
    }

    /** It ran into somebody, or was hit. @param share of its speed that it keeps */
    public void check(double share) {
        gait *= share;
        if (getControllingPassenger() instanceof Player) {
            // Its rider's own game moves the horse, and has to be told.
            setDeltaMovement(getDeltaMovement().scale(share));
            syncVelocity = true;
        }
    }

    @Override
    public LivingEntity getControllingPassenger() {
        if (isWild()) {
            return null;
        }
        return getFirstPassenger() instanceof Player p ? p : super.getControllingPassenger();
    }

    @Override
    protected void tickRidden(Player rider, Vec3 input) {
        super.tickRidden(rider, input);
        if (!isLocalInstanceAuthoritative()) {
            return;
        }
        double most = Gallop.turn(gait);
        turned = Math.clamp(-rider.xxa * 1.3, -1, 1) * most;
        setYRot((float) (getYRot() + turned));
        yBodyRot = getYRot();
        setYHeadRot(getYRot());
        double wish = rider.zza > 0 ? 1 : rider.zza < 0 ? gait > 0.02 ? 0 : -1 : 0.0001;
        if (isInWater()) {
            wish = Math.min(wish, 0.3);
        }
        gait = Gallop.speed(steed, gait, wish);
    }

    @Override
    protected Vec3 getRiddenInput(Player rider, Vec3 input) {
        return Vec3.ZERO;
    }

    @Override
    public void travel(Vec3 input) {
        boolean ridden = driven || getControllingPassenger() instanceof Player;
        if (!ridden) {
            super.travel(input);
            gait = getDeltaMovement().horizontalDistance();
            return;
        }
        double a = Math.toRadians(getYRot());
        double v = isInWater() ? Math.min(gait, 0.13) : gait;
        Vec3 now = getDeltaMovement();
        double up = now.y;
        if (leaping && onGround()) {
            up = LEAP;
        }
        leaping = false;
        if (driven && horizontalCollision && (isInWater() || clambering)) {
            up = Math.max(up, CLAMBER);
        }
        clambering = false;
        driven = false;
        setDeltaMovement(-Math.sin(a) * v, up, Math.cos(a) * v);
        double x = getX();
        double z = getZ();
        super.travel(Vec3.ZERO);
        if (horizontalCollision) {
            gait = Math.min(gait, Math.hypot(getX() - x, getZ() - z) + 0.01);
        }
    }

    @Override
    public void tick() {
        super.tick();
        double dx = getX() - lastX;
        double dz = getZ() - lastZ;
        lastX = getX();
        lastZ = getZ();
        if (!level().isClientSide()) {
            if (getControllingPassenger() instanceof Player) {
                // The rider's own game moves the horse; how fast it goes can only be seen.
                double a = Math.toRadians(getYRot());
                double seen = Math.clamp(-dx * Math.sin(a) + dz * Math.cos(a), 0, 1);
                gait = Math.max(seen, gait * 0.8 - 0.004);
            }
            if (isWild()) {
                wildness.tick();
            } else {
                Charge.tick(this);
                loose();
                if (isVehicle() && (tickCount & 3) == (getId() & 3)) {
                    tread = WornGround.step(this, tread);
                }
            }
        }
        hooves(Math.hypot(dx, dz));
    }

    /** Every footfall is heard, two to a stride at a walk and in a roll at a gallop. */
    private void hooves(double way) {
        if (level().isClientSide() || !onGround() || way > 2) {
            return;
        }
        stride += way;
        double length = way < Gallop.WALK ? 0.85 : way < Gallop.CHARGE ? 1.5 : 2.9;
        if (stride > length) {
            stride = 0;
            BlockState ground = level().getBlockState(getBlockPosBelowThatAffectsMyMovement());
            boolean hard = ground.is(BlockTags.MINEABLE_WITH_PICKAXE);
            SoundEvent s = way < Gallop.CHARGE ? hard ? DynastySounds.HOOVES_STONE : DynastySounds.HOOVES_WALK : DynastySounds.HOOVES_GALLOP;
            level().playSound(null, getX(), getY(), getZ(), s, getSoundSource(), (float) Math.min(1, 0.35 + way * 1.3), 0.92F + random.nextFloat() * 0.16F);
        }
    }

    /** A horse whose rider fell runs off, unless somebody it belongs to is near. */
    private void loose() {
        if (isVehicle() || !isAlive()) {
            alone = 0;
            return;
        }
        alone++;
        ServerLevel level = (ServerLevel) level();
        if (owner != null) {
            if (owner.isRemoved() || owner.level() != level || owner.distanceTo(this) > 160) {
                discard();
            }
            return;
        }
        if (alone == LOOSE || alone > LOOSE && alone % 100 == 0) {
            Vec3 to = DefaultRandomPos.getPos(this, 24, 8);
            if (to != null) {
                getNavigation().moveTo(to.x, to.y, to.z, 1.6);
            }
        }
        if (alone > 400 && Footing.unseen(level, position()) || alone > 2400) {
            discard();
        }
    }

    @Override
    public boolean canJump() {
        return onGround();
    }

    @Override
    public void onPlayerJump(int scale) {
        leaping = gait > 0.1;
    }

    @Override
    public void handleStartJump(int scale) {
        playSound(SoundEvents.HORSE_JUMP, 0.5F, 1);
    }

    @Override
    public void handleStopJump() {
    }

    // ---- who sits on it

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || isVehicle() || !isAlive() || player.isSecondaryUseActive()) {
            return super.mobInteract(player, hand);
        }
        if (isWild()) {
            if (player instanceof ServerPlayer p) {
                wildness.meet(p, p.getItemInHand(hand));
            }
            return InteractionResult.SUCCESS;
        }
        if (!level().isClientSide()) {
            player.setYRot(getYRot());
            player.setXRot(0);
            if (player.startRiding(this)) {
                playSound(DynastySounds.SADDLE, 0.8F, 1);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        super.positionRider(rider, move);
        if (rider instanceof LivingEntity l) {
            l.yBodyRot = getYRot();
        }
        if (rider instanceof Player p && isLocalInstanceAuthoritative() && level().isClientSide()) {
            // Whoever sits on it turns with it, and may still look where they like.
            p.setYRot((float) (p.getYRot() + turned));
            p.setYHeadRot((float) (p.getYHeadRot() + turned));
            turned = 0;
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        for (double side : new double[] {90, -90, 180, 0}) {
            Vec3 way = getCollisionHorizontalEscapeVector(getBbWidth(), rider.getBbWidth(), (float) (getYRot() + side));
            for (double up : new double[] {0, 1, -1}) {
                Vec3 at = position().add(way.x, up, way.z);
                if (level().noCollision(rider, rider.getDimensions(rider.getPose()).makeBoundingBox(at))) {
                    return at;
                }
            }
        }
        return super.getDismountLocationForPassenger(rider);
    }

    // ---- flesh and blood

    /** A horse cannot parry, and does not know what is happening. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt) {
            check(Impact.CHECKED);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        LivingEntity rider = rider();
        super.die(source);
        if (rider != null && level() instanceof ServerLevel level) {
            rider.stopRiding();
            Charge.thrown(level, rider, this);
        }
        ejectPassengers();
        if (owner instanceof ServerPlayer p && Heroes.of(p) instanceof Hero hero) {
            hero.stable().struck();
        }
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= LIES && !level().isClientSide() && !isRemoved()) {
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public boolean isPickable() {
        return isAlive() && super.isPickable();
    }

    /** Nobody who fights is pushed about by a crowd, and nobody pushes a horse. */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return isWild() && super.shouldBeSaved();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason why, SpawnGroupData herd) {
        if (isWild()) {
            setBreed(Breed.any(new SplittableRandom(random.nextLong())));
        }
        return super.finalizeSpawn(level, difficulty, why, herd);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("coat", coat());
        out.putInt("breed", breed().packed());
        if (isWild()) {
            out.putInt("trust", wildness.trust());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        // Before its health is read, which may not be more than it can have.
        setBreed(Breed.unpacked(in.getIntOr("breed", 0)));
        super.readAdditionalSaveData(in);
        setCoat(in.getIntOr("coat", coat()));
        if (isWild()) {
            wildness.trust(in.getIntOr("trust", 0));
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return !isWild() && owner == null && !isVehicle();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 500;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return gait > 0.05 ? DynastySounds.HORSE_SNORT : DynastySounds.HORSE_IDLE;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return random.nextInt(3) == 0 ? DynastySounds.HORSE_HURT : null;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return DynastySounds.HORSE_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // See hooves.
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(COAT, 0);
        data.define(BREED, 0);
        data.define(COLOURS, "");
    }

    /**
     * Puts a rider into the saddle, on a horse of the kind they are trained to ride.
     *
     * @param level level
     * @param rider somebody who is already in the world
     * @param kind kind of horse; null for the one their role has, if it has any
     * @param colours culture whose colours the horse wears
     * @return the horse; null if they go on foot
     */
    public static Warhorse under(ServerLevel level, HumanoidNpc rider, String kind, String colours) {
        String on = kind == null ? rider.role().steed().map(Steed::id).orElse(null) : kind;
        if (on == null) {
            return null;
        }
        Warhorse h = Horses.create(level, on);
        h.snapTo(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), 0);
        h.setColours(colours);
        level.addFreshEntity(h);
        rider.startRiding(h, true, false);
        return h;
    }

    /** Takes somebody out of the world, and their horse with them. @param who a person */
    public static void dismiss(HumanoidNpc who) {
        if (who.getVehicle() instanceof Warhorse h) {
            h.discard();
        }
        who.discard();
    }
}
