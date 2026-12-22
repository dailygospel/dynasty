package dev.dynasty.mod.net;

import dev.dynasty.mod.DynastyMod;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Something the server tells a player now and then: a sentence in a conversation, the state of their character, prices.
 * The body is one of the records in {@link Topics}, as text; what comes many times a second has payloads of its own.
 *
 * @param topic name of the record
 * @param body the record as JSON
 */
public record News(String topic, String body) implements CustomPacketPayload {
    private static final int MOST = 1 << 20;
    /** Payload type. */
    public static final Type<News> TYPE = new Type<>(DynastyMod.id("news"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, News> CODEC = StreamCodec.of((b, n) -> {
        b.writeUtf(n.topic);
        b.writeByteArray(n.body.getBytes(StandardCharsets.UTF_8));
    }, b -> new News(b.readUtf(), new String(b.readByteArray(MOST), StandardCharsets.UTF_8)));

    @Override
    public Type<News> type() {
        return TYPE;
    }
}
