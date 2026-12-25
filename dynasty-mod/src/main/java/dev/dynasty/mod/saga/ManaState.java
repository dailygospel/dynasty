package dev.dynasty.mod.saga;

import dev.dynasty.mod.DynastyMod;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Mana left to a player.
 *
 * @param now points
 * @param most points when full
 * @param free spells on the wheel that would cost nothing right now
 */
public record ManaState(float now, float most, List<String> free) implements CustomPacketPayload {
    /** Payload type. */
    public static final Type<ManaState> TYPE = new Type<>(DynastyMod.id("mana"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ManaState> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, ManaState::now,
            ByteBufCodecs.FLOAT, ManaState::most, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ManaState::free, ManaState::new);

    @Override
    public Type<ManaState> type() {
        return TYPE;
    }
}
