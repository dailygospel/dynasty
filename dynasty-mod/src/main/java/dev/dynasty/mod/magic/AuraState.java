package dev.dynasty.mod.magic;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What lies on somebody, as far as others can see it.
 *
 * @param entity whom
 * @param ward share of their ward that still holds; 0 for none
 * @param marks one bit for every {@link Mark}
 */
public record AuraState(int entity, float ward, int marks) implements CustomPacketPayload {
    /** What can be seen on somebody besides a ward. */
    public enum Mark {
        /** Their skin is stone. */
        STONE,
        /** Missiles fly back from them. */
        MIRROR,
        /** They bleed. */
        BLEEDING,
        /** They take more harm than usual. */
        BARE,
        /** Their wounds close by and by. */
        GLOW,
        /** They were called here, and will go again. */
        CALLED,
        /** They run on borrowed legs. */
        FLEET
    }

    /** Payload type. */
    public static final Type<AuraState> TYPE = new Type<>(DynastyMod.id("aura"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, AuraState> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, AuraState::entity,
            ByteBufCodecs.FLOAT, AuraState::ward, ByteBufCodecs.VAR_INT, AuraState::marks, AuraState::new);

    /**
     * @param mark one of them
     * @return whether it lies on them
     */
    public boolean has(Mark mark) {
        return (marks & 1 << mark.ordinal()) != 0;
    }

    /** @return whether there is nothing to be seen */
    public boolean isPlain() {
        return ward <= 0 && marks == 0;
    }

    @Override
    public Type<AuraState> type() {
        return TYPE;
    }
}
