package dev.dynasty.mod.entity;

import java.util.Locale;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** What a host carries along and puts up where it stays. It goes when the host goes, and is never saved. */
public final class Baggage extends Entity {
    /** Kinds of baggage. */
    public enum Kind {
        /** A standard, wedged upright with stones. */
        STANDARD(0.8F, 3.9F),
        /** A tent for five. */
        TENT(2.7F, 2.1F),
        /** The marshal's own. */
        PAVILION(4.9F, 3.2F),
        /** Spears and a shield against a rail. */
        RACK(1.1F, 1.5F),
        /** A pot on three poles, which wants a fire under it. */
        POT(0.9F, 1.9F);

        private final EntityDimensions size;

        Kind(float width, float height) {
            size = EntityDimensions.fixed(width, height);
        }

        /** @return name of its picture and mesh */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Baggage.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> COLOURS = SynchedEntityData.defineId(Baggage.class, EntityDataSerializers.STRING);

    /**
     * @param type entity type
     * @param level level
     */
    public Baggage(EntityType<? extends Baggage> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /**
     * Puts something up.
     *
     * @param level level
     * @param kind what
     * @param colours whose colours it wears, without namespace
     * @param at where its middle stands
     * @param yaw degrees it faces
     * @return the thing, already in the world
     */
    public static Baggage put(ServerLevel level, Kind kind, String colours, Vec3 at, float yaw) {
        Baggage b = new Baggage(DynastyEntities.BAGGAGE, level);
        b.entityData.set(KIND, kind.ordinal());
        b.entityData.set(COLOURS, colours);
        b.snapTo(at.x, at.y, at.z, yaw, 0);
        b.refreshDimensions();
        level.addFreshEntity(b);
        return b;
    }

    /** @return what it is */
    public Kind kind() {
        return Kind.values()[Math.floorMod(entityData.get(KIND), Kind.values().length)];
    }

    /** @return whose colours it wears, without namespace */
    public String colours() {
        return entityData.get(COLOURS);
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

    /** Canvas on poles stops whoever walks into it; there is a way round a standard. */
    @Override
    public boolean canBeCollidedWith(Entity by) {
        return kind() != Kind.STANDARD && kind() != Kind.POT;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(KIND, 0);
        data.define(COLOURS, "");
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
