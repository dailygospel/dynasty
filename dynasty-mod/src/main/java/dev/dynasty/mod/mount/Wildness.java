package dev.dynasty.mod.mount;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What it takes to make a wild horse one's own: something it likes to eat until it trusts, and then staying in the saddle.
 * One of these belongs to every wild horse.
 */
public final class Wildness {
    /** Trust from which on a horse lets somebody onto its back. With all of it, it never throws them. */
    public static final int NEAR = 50;
    private static final int ALL = 100;
    /** Trust gained by staying on until thrown. */
    private static final int LESSON = 12;
    /** Ticks until it has swallowed. */
    private static final int BITE = 20;
    /** Ticks it tries to get rid of a rider. */
    private static final int BUCKS = 70;
    private static final Map<Item, Integer> TREATS = Map.of(Items.APPLE, 18, Items.CARROT, 18, Items.WHEAT, 10, Items.SUGAR, 10, Items.HAY_BLOCK, 30, Items.GOLDEN_CARROT, 45, Items.GOLDEN_APPLE, 60);
    /** Horses of the game DYNASTY is built on that have just come into the world. */
    private static final List<AbstractHorse> STRANGERS = new ArrayList<>();

    private final Warhorse horse;
    private int trust;
    private int fed;
    private int bucks;
    private double heading;

    Wildness(Warhorse horse) {
        this.horse = horse;
    }

    /** Sees to it that no other horses than DYNASTY's roam a campaign, not even in places that were explored before. */
    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof AbstractHorse h && !h.isTamed() && (h.getType() == EntityTypes.HORSE || h.getType() == EntityTypes.DONKEY || h.getType() == EntityTypes.MULE)) {
                STRANGERS.add(h);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (STRANGERS.isEmpty()) {
                return;
            }
            Campaign c = CampaignManager.campaign();
            for (AbstractHorse h : List.copyOf(STRANGERS)) {
                if (c != null && h.level() == c.level() && !h.isRemoved() && !h.isVehicle()) {
                    replace(c.level(), h);
                }
            }
            STRANGERS.clear();
        });
    }

    /**
     * @param level level
     * @param stranger a horse that does not belong here
     * @return the wild horse that stands there now
     */
    public static Warhorse replace(ServerLevel level, AbstractHorse stranger) {
        Warhorse h = Horses.wild(level, stranger.getType() == EntityTypes.HORSE && stranger.getRandom().nextInt(3) == 0 ? "courser" : "rouncey");
        h.snapTo(stranger.getX(), stranger.getY(), stranger.getZ(), stranger.getYRot(), 0);
        h.finalizeSpawn(level, level.getCurrentDifficultyAt(h.blockPosition()), EntitySpawnReason.CONVERSION, null);
        stranger.discard();
        level.addFreshEntity(h);
        return h;
    }

    /** Herds graze wherever other animals would, and camels too. */
    static boolean grazes(EntityType<Warhorse> type, ServerLevelAccessor level, EntitySpawnReason why, BlockPos at, net.minecraft.util.RandomSource random) {
        BlockState ground = level.getBlockState(at.below());
        return (ground.is(BlockTags.ANIMALS_SPAWNABLE_ON) || ground.is(BlockTags.CAMELS_SPAWNABLE_ON)) && level.getRawBrightness(at, 0) > 8;
    }

    /**
     * @param stack something to eat
     * @return how much trust a wild horse gives for it; 0 if it does not care
     */
    public static int likes(ItemStack stack) {
        return TREATS.getOrDefault(stack.getItem(), 0);
    }

    /** @return how far it trusts people, from 0 to 100 */
    public int trust() {
        return trust;
    }

    void trust(int now) {
        trust = Math.clamp(now, 0, ALL);
    }

    /** It runs from people who come upright and with empty hands, until it knows them better. */
    boolean shuns(LivingEntity who) {
        return trust < NEAR && !who.isShiftKeyDown() && likes(who.getMainHandItem()) == 0 && likes(who.getOffhandItem()) == 0;
    }

    /** Somebody holds something out to it, or wants to get on. */
    void meet(ServerPlayer p, ItemStack held) {
        int worth = likes(held);
        if (worth > 0) {
            if (horse.tickCount - fed < BITE && fed > 0) {
                return;
            }
            fed = horse.tickCount;
            held.consume(1, p);
            trust(trust + worth);
            horse.heal(4);
            horse.getNavigation().stop();
            horse.getLookControl().setLookAt(p);
            horse.playSound(SoundEvents.HORSE_EAT, 1, 0.95F + horse.getRandom().nextFloat() * 0.1F);
            ((ServerLevel) horse.level()).sendParticles(ParticleTypes.HEART, horse.getX(), horse.getY() + horse.getBbHeight() + 0.4, horse.getZ(), 2 + worth / 15, 0.5, 0.3, 0.5, 0);
            p.sendOverlayMessage(Component.translatable(trust < NEAR ? "dynasty.wild.eats" : "dynasty.wild.ready", trust));
        } else if (trust < NEAR) {
            p.sendOverlayMessage(Component.translatable("dynasty.wild.shy", trust));
            horse.playSound(DynastySounds.HORSE_SNORT, 1, 1.1F);
        } else {
            p.setYRot(horse.getYRot());
            if (p.startRiding(horse)) {
                horse.playSound(DynastySounds.SADDLE, 0.8F, 1);
                bucks = BUCKS;
                heading = horse.getYRot();
                p.sendOverlayMessage(Component.translatable("dynasty.wild.hold", trust));
            }
        }
    }

    /** It bucks and spins as long as somebody sits on it, and then it has made up its mind. */
    void tick() {
        if (!(horse.getFirstPassenger() instanceof ServerPlayer p)) {
            bucks = 0;
            return;
        }
        bucks--;
        if (bucks % 14 == 0) {
            heading += (horse.getRandom().nextBoolean() ? 1 : -1) * (50 + horse.getRandom().nextInt(70));
            horse.leap();
            if (horse.getRandom().nextInt(2) == 0) {
                horse.playSound(DynastySounds.HORSE_SNORT, 1, 1.15F);
            }
        }
        horse.drive(horse.getYRot() + Math.clamp(Math.IEEEremainder(heading - horse.getYRot(), 360), -11, 11), 0.12);
        if (bucks > 0) {
            return;
        }
        Hero hero = Heroes.of(p);
        if (hero != null && hero.isMade() && horse.getRandom().nextInt(ALL) < trust) {
            hero.stable().tame(horse);
            return;
        }
        trust(trust + LESSON);
        p.stopRiding();
        double a = Math.toRadians(horse.getYRot());
        p.setDeltaMovement(Math.cos(a) * 0.45, 0.4, Math.sin(a) * 0.45);
        p.syncVelocity = true;
        horse.playSound(DynastySounds.HORSE_HURT, 0.7F, 1.2F);
        p.sendOverlayMessage(Component.translatable("dynasty.wild.thrown", trust));
    }

    /** @param who a player @return whether a wild horse would be interested in what they hold */
    public static boolean tempts(Player who) {
        return likes(who.getMainHandItem()) > 0;
    }
}
