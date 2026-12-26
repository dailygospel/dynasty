package dev.dynasty.mod.saga;

import com.google.common.collect.Iterables;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.worldgen.SettlementBuilder;
import dev.dynasty.terrain.SitePlan;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;

/** The beds that came with the world: whose they are, and who may sleep in them. Beds that players put down are Minecraft's business. */
final class Beds {
    /** Ticks for which a room is paid. */
    private static final int STAY = 24000;
    /** Blocks within which nobody falls asleep while somebody is after them. */
    private static final double PERIL = 16;
    private static final Block[] KINDS = BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof BedBlock).toArray(Block[]::new);

    /** Where the beds of a building stand; the same for as long as the world does. */
    private static final Map<SitePlan.Piece, Set<BlockPos>> PLACES = new IdentityHashMap<>();

    /**
     * A bed somebody else made.
     *
     * @param plan settlement
     * @param inn whether it is for guests who pay
     */
    record Bed(SitePlan plan, boolean inn) {
    }

    /** A room that is paid for, saved with the player. */
    private record Room(int town, long until) {
        private static final Codec<Room> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("town").forGetter(Room::town),
                Codec.LONG.fieldOf("until").forGetter(Room::until)).apply(i, Room::new));
    }

    private static final AttachmentType<Room> ROOM = AttachmentRegistry.create(DynastyMod.id("room"), b -> b.persistent(Room.CODEC).copyOnDeath());

    private Beds() {
    }

    /** Hooks into the server. */
    static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p && !p.isSpectator()
                && use(p, hit.getBlockPos()) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> PLACES.clear());
    }

    /**
     * @param world a level
     * @param pos a block
     * @return the bed there; null if there is none, or one that did not come with the world, or nobody is left to mind
     */
    static Bed of(Level world, BlockPos pos) {
        Campaign c = CampaignManager.campaign();
        return c != null && world == c.level() && world.getBlockState(pos).getBlock() instanceof BedBlock ? of(c, pos) : null;
    }

    /** Whose bed the plans of the campaign put there. */
    static Bed of(Campaign c, BlockPos pos) {
        for (SitePlan plan : c.land().plans()) {
            // A square: houses in the corners of a town are farther out than its reach.
            if (plan.info().ruined() || Math.abs(pos.getX() - plan.info().site().x()) > plan.reach() || Math.abs(pos.getZ() - plan.info().site().z()) > plan.reach()) {
                continue;
            }
            for (SitePlan.Piece p : Iterables.concat(plan.below(), plan.pieces())) {
                if (pos.getX() >= p.x() && pos.getX() <= p.maxX() && pos.getZ() >= p.z() && pos.getZ() <= p.maxZ()
                        && PLACES.computeIfAbsent(p, q -> SettlementBuilder.find(c.level(), q, KINDS)).contains(pos)) {
                    return new Bed(plan, p.blueprint().function().equals("inn"));
                }
            }
        }
        return null;
    }

    // ---- who may

    /**
     * @param h somebody
     * @param b a bed
     * @return whether nobody would mind: it is paid for, stands on their own land, or was offered to them
     */
    static boolean welcome(Hero h, Bed b) {
        var at = b.plan.info().site().id();
        // Maud's thanks for the silence: a bed whenever they want one.
        return Court.isMine(h, at) || b.inn && paid(h, b.plan) || at.equals(h.campaign().homeland().home()) && h.value("done:bell") > 0;
    }

    /**
     * @param h somebody
     * @param plan the settlement they are in; null in the wilds
     * @return whether a room is waiting for them at the inn
     */
    static boolean paid(Hero h, SitePlan plan) {
        return plan != null && h.player().getAttached(ROOM) instanceof Room r && r.town == plan.info().site().id().value() && now(h) < r.until;
    }

    /** The innkeeper has the money: any bed upstairs, for one sleep within a day. */
    static void rent(Hero h) {
        SitePlan here = h.here();
        if (here != null) {
            h.player().setAttached(ROOM, new Room(here.info().site().id().value(), now(h) + STAY));
        }
    }

    /** Whoever has slept has had what they paid for. */
    static void leave(Hero h) {
        h.player().removeAttached(ROOM);
    }

    private static long now(Hero h) {
        return h.campaign().level().getOverworldClockTime();
    }

    // ---- lying down

    private static boolean use(ServerPlayer p, BlockPos pos) {
        Bed b = of(p.level(), pos);
        if (b == null) {
            return false;
        }
        if (!(Heroes.of(p) instanceof Hero h) || !h.isMade()) {
            return true;
        }
        if (!p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(PERIL), m -> m.isAlive() && m.getTarget() == p).isEmpty()) {
            h.notice("hint", Line.of("dynasty.notice.bed.peril"), Line.of("dynasty.notice.bed.peril.text"));
        } else if (p.isCreative() || welcome(h, b)) {
            if (b.inn) {
                leave(h);
            }
            Deeds.rest(h);
        } else {
            Law.trespass(h, b);
        }
        return true;
    }
}
