package dev.dynasty.mod.combat.net;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Something large broke: the cue for dust, splinters and a ground that trembles.
 *
 * @param kind what
 * @param at where
 * @param way where it came from, as a vector whose length says how wide it spreads
 */
public record SiegeFx(Kind kind, Vec3 at, Vec3 way) implements CustomPacketPayload {
    /** What breaks. */
    public enum Kind {
        /** A stone from a trebuchet meets a wall. */
        IMPACT,
        /** A stretch of wall comes down. */
        COLLAPSE,
        /** The ram meets the gate. */
        RAM,
        /** The gate gives way. */
        GATE,
        /** A ladder or a bridge hits stone, or the ground. */
        THUD,
        /** A stone dropped from the wall. */
        STONE
    }

    /** Payload type. */
    public static final Type<SiegeFx> TYPE = new Type<>(DynastyMod.id("siege_fx"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, SiegeFx> CODEC = StreamCodec.of((b, f) -> {
        b.writeEnum(f.kind);
        Vec3.STREAM_CODEC.encode(b, f.at);
        Vec3.STREAM_CODEC.encode(b, f.way);
    }, b -> new SiegeFx(b.readEnum(Kind.class), Vec3.STREAM_CODEC.decode(b), Vec3.STREAM_CODEC.decode(b)));

    @Override
    public Type<SiegeFx> type() {
        return TYPE;
    }
}
