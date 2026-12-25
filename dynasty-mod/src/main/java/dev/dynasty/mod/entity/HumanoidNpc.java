package dev.dynasty.mod.entity;

import dev.dynasty.combat.Gear;
import dev.dynasty.combat.Grade;
import dev.dynasty.combat.Role.Side;
import dev.dynasty.combat.Role;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.people.Retinue.Comrade;
import dev.dynasty.mod.people.WornGround;
import dev.dynasty.mod.magic.Sorcery;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Talks;
import dev.dynasty.mod.war.Service;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A person nobody plays. Holds real weapons, fights by the same rules as the player and is animated by the same clips.
 * Outlaws and the drowned attack on sight; everybody else only defends themselves and their neighbours.
 */
public final class HumanoidNpc extends PathfinderMob {
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> PASTIME = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> REST = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.BOOLEAN);
    /** Which side of a battle they are on: 0 for none, otherwise 1 or 2. */
    private static final EntityDataAccessor<Integer> RANKS = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.INT);
    /** Whose standard they carry; empty if none. */
    private static final EntityDataAccessor<String> TITLE = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ARMS = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> SIGNED = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> STANDARD = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> SHIELDED = SynchedEntityData.defineId(HumanoidNpc.class, EntityDataSerializers.BOOLEAN);

    /** Trades that men and women follow alike; every other look is a woman. */
    private static final List<String> MIXED = List.of("commoner", "merchant", "innkeeper", "archer", "lantern_adept", "lantern_magus");
    /** Soldiers are named after their people, {@code vaelmark_hunter}; among them, too, every other look is a woman. */
    private static final List<String> PEOPLES = List.of("ostrane", "vaelmark", "sarith", "druhmar", "celestine", "grael");
    private static final double EARSHOT = 4.5;
    /** How often a suit, a helmet or a billet is still good when an outlaw falls, and how often armour is better than plain. */
    private static final float ARMOUR_LEFT = 0.05F;
    private static final float STEEL_LEFT = 0.08F;
    private static final float WELL_MADE = 0.2F;

    private final Role role;
    private Purpose purpose = Purpose.NONE;
    /** Tick until which nobody shouts again. */
    private int hoarse;
    /** Column they last left a footprint in. */
    private long tread = Long.MIN_VALUE;
    private Goal task;
    private Service service;
    private boolean threading;
    private Goal duty;
    private Player partner;
    private LivingEntity quarry;

    HumanoidNpc(EntityType<HumanoidNpc> type, Level level, Role role) {
        super(type, level);
        this.role = role;
        moveControl = new Footwork(this);
        getNavigation().setCanOpenDoors(true);
        // Goals are registered by the super constructor, before the role is known.
        if (!level.isClientSide()) {
            targets();
            dress();
            entityData.set(LOOK, random.nextInt(role.looks()));
        }
    }

    static AttributeSupplier.Builder attributes(Role role) {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, role.health() / Combat.POINTS)
                .add(Attributes.MOVEMENT_SPEED, role.speed())
                .add(Attributes.KNOCKBACK_RESISTANCE, role.size() > 1.2 ? 0.9 : role.size() > 1.04 ? 0.35 : 0)
                .add(Attributes.STEP_HEIGHT, 1.2)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 0.6)
                .add(Attributes.FOLLOW_RANGE, role.weapon().type() == WeaponClass.BOW ? 28 : 22);
    }

    private void dress() {
        if (role.weapon().type() != WeaponClass.UNARMED) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get(role.weapon().id())));
            setDropChance(EquipmentSlot.MAINHAND, isOutlaw() ? 0.12F : 0);
        }
        role.shield().ifPresent(s -> {
            setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(DynastyItems.get(s)));
            setDropChance(EquipmentSlot.OFFHAND, isOutlaw() ? 0.1F : 0);
        });
    }

    // ---- mind

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new TalkGoal(this));
        goalSelector.addGoal(2, new FightGoal(this));
        goalSelector.addGoal(3, new OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new BankGoal(this));
        goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return task == null && super.canUse();
            }
        });
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.55) {
            @Override
            public boolean canUse() {
                return task == null && !isPosing() && super.canUse();
            }
        });
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 7) {
            @Override
            public boolean canUse() {
                return !isPosing() && super.canUse();
            }
        });
        goalSelector.addGoal(8, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return !isPosing() && super.canUse();
            }
        });
    }

    private void targets() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        if (role.side() != Side.CROWN) {
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
            targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, HumanoidNpc.class, 20, true, false, (t, l) -> isEnemy(t)));
        } else if (role.weapon().type() != WeaponClass.UNARMED) {
            targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, HumanoidNpc.class, 20, true, false, (t, l) -> isEnemy(t)));
            targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Mob.class, 20, true, false, (t, l) -> t instanceof Enemy || Worksites.isBeast(t)));
        }
    }

    /**
     * Gives them a reason to be here, and what to do about it.
     *
     * @param why the reason
     * @param business what they do unless they fight or talk; null to leave them to themselves
     */
    public void give(Purpose why, Goal business) {
        purpose = why;
        entityData.set(TITLE, why.title() == null ? "" : why.title());
        setPersistenceRequired();
        goalSelector.removeAllGoals(g -> g == task);
        task = business;
        if (business != null) {
            goalSelector.addGoal(4, business);
        }
    }

    /** @return key of what they are called besides their name: their office, or else their trade */
    public String title() {
        String office = entityData.get(TITLE);
        return office.isEmpty() ? "dynasty.role." + role.id() : office;
    }

    /**
     * @param priority lower comes first
     * @param goal another way to pick an enemy
     */
    public void targets(int priority, Goal goal) {
        targetSelector.addGoal(priority, goal);
    }

    /** @param goal something that comes before their daily business, though after talking and fighting */
    public void duty(Goal goal) {
        goalSelector.addGoal(3, goal);
    }

    // ---- battle

    /**
     * Sends somebody into a battle. Until they are discharged it decides where they go and whom they fight.
     *
     * @param serves their place in it
     * @param orders goal that carries out what the battle wants
     */
    public void enlist(Service serves, Goal orders) {
        discharge();
        service = serves;
        duty = orders;
        setTarget(null);
        getNavigation().stop();
        goalSelector.addGoal(1, orders);
        targetSelector.disableControlFlag(Goal.Flag.TARGET);
    }

    /** @param on whether they make their way through doors and past corners just now, where nobody may shove them off their path */
    public void setThreading(boolean on) {
        threading = on;
    }

    /** The battle is over for them. */
    public void discharge() {
        if (service != null) {
            service = null;
            goalSelector.removeGoal(duty);
            duty = null;
            targetSelector.enableControlFlag(Goal.Flag.TARGET);
            setAggressive(false);
            setRanks(0);
            bear("");
            wear("", false);
            draw(false);
        }
    }

    /** @return their place in a battle; null if they are in none */
    public Service service() {
        return service;
    }

    /** @param side 0 if they are in no battle, otherwise 1 or 2 */
    public void setRanks(int side) {
        entityData.set(RANKS, side);
    }

    /** @return which side of a battle they are on: 0 for none, otherwise 1 or 2 */
    public int ranks() {
        return entityData.get(RANKS);
    }

    /**
     * Takes a standard into the left hand, which has to let go of a shield for it.
     *
     * @param culture whose colours it shows, without namespace; empty to put it down
     */
    public void bear(String culture) {
        entityData.set(STANDARD, culture);
        if (!culture.isEmpty()) {
            setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
    }

    /** @return whose standard they carry, without namespace; empty if none */
    public String bears() {
        return entityData.get(STANDARD);
    }

    /**
     * Puts on the colours of a house. Only those who are dressed out of the wardrobe have anything to change into.
     *
     * @param arms whose, see {@link dev.dynasty.mod.war.Heraldry}; empty for what they usually wear
     * @param signed whether they bind its colour around chest and arms as well, as people do who face others in the same clothes
     */
    public void wear(String arms, boolean signed) {
        entityData.set(ARMS, arms);
        entityData.set(SIGNED, signed);
    }

    /** @return whose colours they wear; empty for what they usually wear */
    public String arms() {
        return entityData.get(ARMS);
    }

    /** @return whether they have bound the colour of their own side around themselves */
    public boolean isSigned() {
        return entityData.get(SIGNED);
    }

    /** Puts weapon and shield aside, until there is somebody to use them on. */
    public void layDownArms() {
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }

    /** Whoever sits on a horse can duck. */
    @Override
    public boolean isInWall() {
        return !isPassenger() && super.isInWall();
    }

    @Override
    public void setAggressive(boolean aggressive) {
        if (aggressive && !isAggressive() && getMainHandItem().isEmpty()) {
            dress();
        }
        super.setAggressive(aggressive);
    }

    /**
     * Takes another weapon into the hand.
     *
     * @param side whether it is their second one; false for the first
     */
    public void draw(boolean side) {
        Weapon w = side && role.sidearm().isPresent() ? role.sidearm().get() : role.weapon();
        if (w.type() != WeaponClass.UNARMED && !getMainHandItem().is(DynastyItems.get(w.id()))) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get(w.id())));
            if (w.isBlade()) {
                playSound(DynastySounds.DRAW, 0.6F, 1);
            }
        }
    }

    /**
     * Steps during this tick.
     *
     * @param forward share ahead
     * @param left share to the left
     * @param blocks blocks per tick
     */
    public void feet(double forward, double left, double blocks) {
        ((Footwork) moveControl).step(forward, left, blocks);
    }

    /**
     * Turns towards something. The game's own way of doing so fails when it goes from nought to minus nought.
     *
     * @param from degrees
     * @param to degrees
     * @param most how far at most
     * @return where that ends
     */
    public static float turn(float from, float to, float most) {
        return from + Math.clamp(Mth.wrapDegrees(to - from), -most, most);
    }

    /**
     * @param blocks blocks per tick
     * @return the pace at which their navigation takes them along that fast
     */
    public double pace(double blocks) {
        return Footwork.pace(blocks, getAttributeValue(Attributes.MOVEMENT_SPEED));
    }

    /** @param times how many times as much they can take as others of their kind */
    public void toughen(double times) {
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(role.health() / Combat.POINTS * times);
            setHealth(getMaxHealth());
        }
    }

    /** @return why they are here */
    public Purpose purpose() {
        return purpose;
    }

    /** @return whose side they are on; for most people that goes by their role */
    public Side side() {
        return purpose == null ? role.side() : purpose.side(this);
    }

    /** @return whether it lives by robbing others */
    public boolean isOutlaw() {
        return side() == Side.OUTLAW;
    }

    /**
     * @param other somebody
     * @return whether they are out to hurt each other
     */
    public boolean isEnemy(LivingEntity other) {
        // Nobody fights on their knees, and nobody strikes somebody who does.
        if (isPermanentlyInvulnerable() || other instanceof HumanoidNpc beaten && beaten.isPermanentlyInvulnerable()) {
            return false;
        }
        if (other instanceof Warhorse horse) {
            return horse.rider() != null && isEnemy(horse.rider());
        }
        if (service != null && (other instanceof HumanoidNpc || other instanceof Player)) {
            return service.battle().isEnemy(service.side(), other);
        }
        if (other instanceof HumanoidNpc npc) {
            return npc.service == null && npc.side() != side() && !purpose.truce(this, other) && !npc.purpose.truce(npc, this);
        }
        return other instanceof Player ? purpose.hostile(this, other) || side() != Side.CROWN && !purpose.truce(this, other) : other instanceof Enemy || Worksites.isBeast(other) || other == getLastHurtByMob();
    }

    /**
     * Whether a player's blow may land. Neighbours and comrades are safe from a careless swing; an outlaw who keeps a truce
     * is not, and will remember it.
     *
     * @param by the player
     * @return whether it may
     */
    public boolean mayBeStruck(Player by) {
        return !isPermanentlyInvulnerable() && (service != null ? service.battle().isEnemy(service.side(), by) : side() != Side.CROWN || purpose.hostile(this, by));
    }

    @Override
    public void setTarget(LivingEntity target) {
        super.setTarget(target);
        quarry = target;
    }

    /**
     * Whom they are after, without asking whether they still should be: {@link #getTarget} asks {@link #canAttack}, which asks
     * {@link Purpose#pursues}, so whoever answers there must not ask back.
     *
     * @return the last one they were set on; null if they were called off
     */
    public LivingEntity quarry() {
        return quarry;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && isEnemy(target) && (service != null || purpose.pursues(this, target));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        Combat.of(this).tick();
        purpose.tick(this);
        if ((tickCount & 3) == (getId() & 3)) {
            tread = WornGround.step(this, tread);
        }
        if (service == null && getTarget() != null && !(isEnemy(getTarget()) && purpose.pursues(this, getTarget()))) {
            setTarget(null);
        }
    }

    // ---- company and conversation

    /** @param player whom it talks to; null when the talk is over */
    public void converse(Player player) {
        partner = player;
    }

    /** @return whom it talks to; null if nobody */
    public Player partner() {
        return partner;
    }

    /** @param open whether there is something to talk about, so that players are offered it */
    public void setOpen(boolean open) {
        entityData.set(OPEN, open);
    }

    /** @return whether there is something to talk about */
    public boolean isOpen() {
        return entityData.get(OPEN);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && isOpen() && isAlive() && !isAggressive()) {
            if (player instanceof ServerPlayer p) {
                Talks.begin(p, meant(p, n -> n.purpose instanceof Comrade c && c.leader() == p));
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    /**
     * Whom a player means who speaks to this person. The player's own people crowd around them, so words meant for
     * somebody behind one of them pass by.
     *
     * @param by the player
     * @param own tells the player's own people
     * @return this person, or whoever stands behind
     */
    public HumanoidNpc meant(Player by, Predicate<HumanoidNpc> own) {
        if (!own.test(this)) {
            return this;
        }
        Vec3 eye = by.getEyePosition();
        Vec3 end = eye.add(by.getLookAngle().scale(EARSHOT));
        return level().getEntitiesOfClass(HumanoidNpc.class, by.getBoundingBox().inflate(EARSHOT), n -> n.isOpen() && n.isAlive() && !n.isAggressive()
                && !own.test(n) && n.getBoundingBox().inflate(0.15).clip(eye, end).isPresent() && by.hasLineOfSight(n)).stream()
                .min(Comparator.comparingDouble(by::distanceToSqr)).orElse(this);
    }

    // ---- body

    /** @return what kind of fighter it is */
    public Role role() {
        return role;
    }

    /** @return which of its faces it wears */
    public int look() {
        return Math.floorMod(entityData.get(LOOK), role.looks());
    }

    /** @param look which face to wear */
    public void setLook(int look) {
        entityData.set(LOOK, Math.floorMod(look, role.looks()));
    }

    /**
     * Dresses somebody as a man or a woman, if their trade has clothes for both: women's looks are the odd ones.
     *
     * @param woman whether it is a woman
     * @param look any number
     */
    public void setLook(boolean woman, int look) {
        setLook(isMixed() ? 2 * Math.floorMod(look, role.looks() / 2) + (woman ? 1 : 0) : look);
    }

    private boolean isMixed() {
        return MIXED.contains(role.id()) || PEOPLES.contains(role.id().split("_")[0]);
    }

    /** @return whether it looks, and sounds, like a woman */
    public boolean isWoman() {
        return switch (role.id()) {
            case "isolde", "esmeray", "reeve", "maelis", "sigrun", "wren", "dace", "ysolt", "yusra", "vesper" -> true;
            default -> isMixed() && (look() & 1) == 1;
        };
    }

    /** @param name what they are called */
    public void setName(String name) {
        setCustomName(name.isEmpty() ? null : Component.literal(name));
    }

    /**
     * Holds a pose, or lets go of it.
     *
     * @param clip animation of what they do; empty to simply stand
     * @param rest whether they sit or lie
     */
    public void pose(String clip, Rest rest) {
        entityData.set(PASTIME, clip);
        entityData.set(REST, rest.ordinal());
        boolean held = rest != Rest.STAND;
        noPhysics = held;
        setNoGravity(held);
    }

    /** @return animation of what they are busy with; empty if nothing */
    public String pastime() {
        return entityData.get(PASTIME);
    }

    /** @return whether they sit or lie */
    public Rest rest() {
        return Rest.values()[entityData.get(REST)];
    }

    private boolean isPosing() {
        return !pastime().isEmpty() || rest() != Rest.STAND;
    }

    /** @param on whether nothing can hurt them for now, which is seen as a shimmering ward */
    public void setShielded(boolean on) {
        entityData.set(SHIELDED, on);
    }

    /** @return whether a ward protects them */
    public boolean isShielded() {
        return entityData.get(SHIELDED);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        LivingEntity by = source.getEntity() instanceof LivingEntity l ? l : null;
        if (by != null && (!isEnemy(by) || role.side() == Side.CROWN && by instanceof Player)) {
            purpose.provoked(this, by);
        }
        if (isShielded() || isPermanentlyInvulnerable()) {
            return false;
        }
        if (damage >= getHealth() && purpose.spared(this, by)) {
            return false;
        }
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && service != null) {
            service.battle().hurt(this, source.getDirectEntity() instanceof Projectile);
        }
        return hurt;
    }

    // ---- voice

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        // Whoever burns does not cry out at every flicker, nor does everybody at every cut.
        if (random.nextFloat() > (source.is(DamageTypeTags.IS_FIRE) && source.getEntity() == null ? 0.3F : 0.75F)) {
            return null;
        }
        return role.nature() != Role.Nature.LIVING ? DynastySounds.DROWNED : DynastySounds.Voice.HURT.of(this);
    }

    /** The drowned have a sound of their own, which the vault plays as they fall apart. */
    @Override
    protected SoundEvent getDeathSound() {
        return role.nature() != Role.Nature.LIVING ? null : DynastySounds.Voice.DEATH.of(this);
    }

    @Override
    protected float getSoundVolume() {
        return 0.8F;
    }

    /** Everybody has a voice, and keeps it. */
    @Override
    public float getVoicePitch() {
        return (0.88F + Math.floorMod(getUUID().hashCode(), 25) / 100F) / (float) Math.max(1, role.size());
    }

    /** Shouts at the enemy, though not every time. */
    void cry() {
        if (role.nature() != Role.Nature.LIVING || tickCount <= hoarse) {
            return;
        }
        if (getMainHandItem().getItem() instanceof WeaponItem w && w.weapon().isBlade()) {
            playSound(DynastySounds.DRAW, 0.7F, 1);
        }
        hoarse = tickCount + 100;
        if (random.nextFloat() < 0.5F) {
            hoarse = tickCount + 400;
            playSound(DynastySounds.Voice.CRY.of(this), 0.9F, getVoicePitch());
        }
    }

    /** Extra blocks a giant keeps between itself and an enemy, so that its bulk does not swallow whoever it fights. */
    public double berth() {
        return Math.max(0, role.size() - 1.1) * 2.6;
    }

    /** In a battle everybody keeps their distance on their own; asking everybody about everybody would take too long. */
    @Override
    protected void pushEntities() {
        if (service == null) {
            super.pushEntities();
        }
    }

    @Override
    public boolean isPushable() {
        return service == null && !threading && rest() == Rest.STAND && role.size() < 1.2 && super.isPushable();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel) {
            LivingEntity by = source.getEntity() instanceof LivingEntity l ? l : null;
            Heroes.slain(this, by);
            Sorcery.fell(this);
            purpose.fallen(this, by);
            if (service != null) {
                service.battle().fallen(this, by);
            }
        }
    }

    /** Most of what outlaws wear is not worth taking off them. */
    private void strip(ServerLevel level) {
        String kind = Gear.KINDS.contains(role.armour().id()) ? role.armour().id() : "padded";
        for (String part : List.of("_armour", "_helmet")) {
            if (random.nextFloat() < ARMOUR_LEFT) {
                spawnAtLocation(level, Make.set(new ItemStack(DynastyItems.get(kind + part)), random.nextFloat() < WELL_MADE ? Grade.FINE : Grade.PLAIN));
            }
        }
        if (random.nextFloat() < STEEL_LEFT) {
            spawnAtLocation(level, new ItemStack(DynastyItems.STEEL));
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (killedByPlayer && role.weapon().type() == WeaponClass.BOW) {
            spawnAtLocation(level, new ItemStack(DynastyItems.ARROW, 2 + random.nextInt(5)));
        }
        if (killedByPlayer && isOutlaw()) {
            strip(level);
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return purpose == Purpose.NONE && super.shouldBeSaved();
    }

    /** @return for how many ticks the body lies there: long enough to finish falling, and the drowned hold together no longer than that */
    public int lies() {
        return !role.breathes() ? 34 : 80;
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= lies() && !level().isClientSide() && !isRemoved()) {
            remove(RemovalReason.KILLED);
        }
    }

    /** Nobody aims at the fallen, or they would lie in the way of the living. */
    @Override
    public boolean isPickable() {
        return isAlive() && super.isPickable();
    }

    /** Somebody in bed is as long as the bed, though they stand no wider than anybody. */
    @Override
    public float getPickRadius() {
        return rest() == Rest.LIE ? 0.6f : super.getPickRadius();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return purpose == Purpose.NONE && role.side() != Side.CROWN;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOOK, 0);
        data.define(PASTIME, "");
        data.define(REST, 0);
        data.define(OPEN, false);
        data.define(SHIELDED, false);
        data.define(RANKS, 0);
        data.define(STANDARD, "");
        data.define(TITLE, "");
        data.define(ARMS, "");
        data.define(SIGNED, false);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("look", look());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setLook(in.getIntOr("look", 0));
    }
}
