package dev.dynasty.mod.saga;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Mana left to a player.
 *
 * @param now points
 * @param most points when full
 */
public record ManaState(float now, float most) implements CustomPacketPayload {
    /** Payload type. */
    public static final Type<ManaState> TYPE = new Type<>(DynastyMod.id("mana"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ManaState> CODEC = StreamCodec.of((b, m) -> {
        b.writeFloat(m.now);
        b.writeFloat(m.most);
    }, b -> new ManaState(b.readFloat(), b.readFloat()));

    @Override
    public Type<ManaState> type() {
        return TYPE;
    }
}
