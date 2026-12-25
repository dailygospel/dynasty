package dev.dynasty.mod.entity;

import dev.dynasty.mod.saga.Talks;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.work.Worksites;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Something a story has left lying there: a journal, half a seal, a shard of a crown. Looking at it opens a conversation. */
public final class Keepsake extends Entity {
    private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(Keepsake.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<String> TOPIC = SynchedEntityData.defineId(Keepsake.class, EntityDataSerializers.STRING);

    private Vec3 rest;

    /**
     * @param type entity type
     * @param level level
     */
    public Keepsake(EntityType<? extends Keepsake> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /**
     * Lays something down.
     *
     * @param level level
     * @param at where
     * @param rest where it comes to rest, if it floats down first
     * @param item what it looks like
     * @param topic conversation it opens
     * @return the thing, already in the world
     */
    public static Keepsake lay(ServerLevel level, Vec3 at, Vec3 rest, ItemStack item, String topic) {
        Keepsake k = new Keepsake(DynastyEntities.KEEPSAKE, level);
        k.entityData.set(ITEM, item);
        k.entityData.set(TOPIC, topic);
        k.rest = rest;
        k.setPos(at);
        level.addFreshEntity(k);
        return k;
    }

    /** @return what it looks like */
    public ItemStack item() {
        return entityData.get(ITEM);
    }

    /** @return conversation it opens */
    public String topic() {
        return entityData.get(TOPIC);
    }

    @Override
    public void tick() {
        super.tick();
        if (rest != null && !level().isClientSide() && position().distanceToSqr(rest) > 0.0004) {
            Vec3 way = rest.subtract(position());
            setPos(position().add(way.scale(Math.min(1, 0.07 / way.length()))));
        }
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    /** Small things among candles and cups are still easy to point at. */
    @Override
    public float getPickRadius() {
        return 0.2F;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND) {
            if (!Worksites.touch(p, this)) {
                Talks.look(p, topic(), position(), () -> {
                    Cast.took(p, this);
                    discard();
                });
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(ITEM, ItemStack.EMPTY);
        data.define(TOPIC, "");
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
