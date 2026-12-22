package dev.dynasty.mod.combat.net;

import dev.dynasty.combat.Direction;
import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What a player wants to do. Never says that anything was hit: that is for the server to find out.
 *
 * @param wish what
 * @param direction where the player is moving
 */
public record FightIntent(Wish wish, Direction direction) implements CustomPacketPayload {
    /** Buttons. */
    public enum Wish { PRESS, RELEASE, GUARD_UP, GUARD_DOWN, DODGE }

    /** Payload type. */
    public static final Type<FightIntent> TYPE = new Type<>(DynastyMod.id("fight_intent"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, FightIntent> CODEC = StreamCodec.of((b, i) -> {
        b.writeEnum(i.wish);
        b.writeEnum(i.direction);
    }, b -> new FightIntent(b.readEnum(Wish.class), b.readEnum(Direction.class)));

    @Override
    public Type<FightIntent> type() {
        return TYPE;
    }
}
