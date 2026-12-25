package dev.dynasty.mod.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Something heavy that is brought before a wall, or flies at it. It goes where the {@link dev.dynasty.mod.war.Assault} puts
 * it, and shows on its own how it swings, rises and falls. It is never saved.
 */
public final class SiegeEngine extends Entity {
    /** Kinds of engines. Low ones are made for the walls of a town, high ones for those of a castle. */
    public enum Kind {
        /** A shed with a tree trunk in it. */
        RAM(3.2F, 3.8F, 0),
        /** Three carry it. */
        LADDER_LOW(1, 9, 0.04F),
        /** Three carry it. */
        LADDER_HIGH(1, 14, 0.04F),
        /** Rolls up to the wall and lets down a bridge. */
        TOWER_LOW(4, 11, 0.035F),
        /** Rolls up to the wall and lets down a bridge. */
        TOWER_HIGH(4, 16, 0.035F),
        /** Throws stones from out of bowshot. */
        TREBUCHET(4, 6, 0),
        /** One of the stones. */
        BOULDER(0.9F, 0.9F, 0);

        private final EntityDimensions size;
        private final float pace;

        Kind(float width, float height, float pace) {
            size = EntityDimensions.fixed(width, height);
            this.pace = pace;
        }

        /** @return whether it leans against something */
        public boolean ladder() {
            return this == LADDER_LOW || this == LADDER_HIGH;
        }

        /** @return whether it is a siege tower */
        public boolean tower() {
            return this == TOWER_LOW || this == TOWER_HIGH;
        }

        /** @return whether it is made for the higher walls */
        public boolean high() {
            return this == LADDER_HIGH || this == TOWER_HIGH;
        }
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RAISED = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> STROKES = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.INT);
    /** Longer ago than anything it does takes. */
    private static final int LONG_AGO = 10_000;

    private float shown = Float.NaN;
    private float before;
    private int since = LONG_AGO;
    private int seen = -1;
    private double rolled;
    private double rolledBefore;

    /**
     * @param type entity type
     * @param level level
     */
    public SiegeEngine(EntityType<? extends SiegeEngine> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /**
     * Puts one up.
     *
     * @param level level
     * @param kind what
     * @param at where its front stands on the ground
     * @param yaw degrees it faces
     * @param raised how far it is up or open, 0 to 1
     * @return the engine, already in the world
     */
    public static SiegeEngine put(ServerLevel level, Kind kind, Vec3 at, float yaw, float raised) {
        SiegeEngine e = new SiegeEngine(DynastyEntities.SIEGE_ENGINE, level);
        e.entityData.set(KIND, kind.ordinal());
        e.entityData.set(RAISED, raised);
        e.snapTo(at.x, at.y, at.z, yaw, 0);
        e.refreshDimensions();
        level.addFreshEntity(e);
        return e;
    }

    /** @return what it is */
    public Kind kind() {
        return Kind.values()[Math.floorMod(entityData.get(KIND), Kind.values().length)];
    }

    /** @param to how far a ladder stands, or a bridge is down, 0 to 1 */
    public void raise(double to) {
        float f = (float) to;
        if (Math.abs(entityData.get(RAISED) - f) > 0.004F) {
            entityData.set(RAISED, f);
        }
    }

    /** The ram strikes, or the trebuchet lets go. */
    public void stroke() {
        entityData.set(STROKES, entityData.get(STROKES) + 1);
    }

    /**
     * @param partial share of the tick that has passed
     * @return how far it is up or open, as it is seen
     */
    public float raised(float partial) {
        return Float.isNaN(shown) ? entityData.get(RAISED) : before + (shown - before) * partial;
    }

    /**
     * @param partial share of the tick that has passed
     * @return ticks since it last struck or threw
     */
    public float since(float partial) {
        return since + partial;
    }

    /**
     * @param partial share of the tick that has passed
     * @return blocks it has rolled so far
     */
    public double rolled(float partial) {
        return rolledBefore + (rolled - rolledBefore) * partial;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            return;
        }
        double x = getX();
        double z = getZ();
        getInterpolation().interpolate();
        rolledBefore = rolled;
        rolled += Math.hypot(getX() - x, getZ() - z);
        float to = entityData.get(RAISED);
        if (Float.isNaN(shown)) {
            shown = to;
        }
        before = shown;
        // What falls falls faster and faster; what is put up takes its time.
        float down = kind().ladder() ? 0.018F + 0.1F * (1 - shown) : kind().pace;
        shown = shown < to ? Math.min(to, shown + kind().pace) : Math.max(to, shown - down);
        int strokes = entityData.get(STROKES);
        since = strokes != seen && seen >= 0 ? 0 : Math.min(LONG_AGO, since + 1);
        seen = strokes;
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 3);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return kind().size;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
        super.onSyncedDataUpdated(data);
        if (KIND.equals(data)) {
            refreshDimensions();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(KIND, 0);
        data.define(RAISED, 0F);
        data.define(STROKES, 0);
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
    protected void readAdditionalSaveData(ValueInput in) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
    }
}
