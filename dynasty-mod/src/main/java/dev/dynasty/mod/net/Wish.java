package dev.dynasty.mod.net;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Something a player would like to happen outside a fight. The server decides whether it does.
 *
 * @param kind what
 * @param what name of the thing concerned; at most a few words, or a character sheet as JSON
 * @param count how many, or which
 */
public record Wish(Kind kind, String what, int count) implements CustomPacketPayload {
    /** What one can wish for. */
    public enum Kind {
        /** Set out as the character described. */
        BEGIN,
        /** Give an answer in a conversation; -1 to walk away. */
        ANSWER,
        /** Cast the spell in a slot of the wheel. */
        CAST,
        /** Pick the spell that a press of the key casts from now on. */
        PICK,
        /** Put a spell into a slot of the wheel. */
        ARRANGE,
        /** Raise an attribute. */
        RAISE,
        /** Take a perk. */
        PERK,
        /** Follow a story on the compass. */
        FOLLOW,
        /** Have the compass point to something that was put away, or stop pointing to it. */
        SEEK,
        /** Give the company an order. */
        ORDER,
        /** Give groups on a battlefield an order: their names, a colon and the order. */
        COMMAND,
        /** Whistle for the horse. */
        WHISTLE,
        /** Send somebody home. */
        DISMISS,
        /** Promote a soldier. */
        PROMOTE,
        /** Buy trade goods. */
        BUY,
        /** Sell trade goods. */
        SELL,
        /** Buy a thing or a tome from a shop. */
        SHOP,
        /** Have the smith better a piece of gear. */
        FORGE,
        /** Hire a soldier. */
        HIRE,
        /** Take on work. */
        ACCEPT,
        /** Give up work. */
        ABANDON,
        /** The counter was closed. */
        DONE,
        /** Give an order concerning land the player holds, in words: see {@link dev.dynasty.mod.holding.Ledger#order}. */
        RULE,
        /** Urge the crown one serves to propose something to another: war, peace, alliance, pact, trade or homage, and the number of that crown. */
        COUNSEL,
        /** Give an order as somebody who wears a crown, in words: a law, land for a vassal, or an answer for an envoy. */
        THRONE
    }

    private static final int LONGEST = 1024;
    /** Payload type. */
    public static final Type<Wish> TYPE = new Type<>(DynastyMod.id("wish"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, Wish> CODEC = StreamCodec.of((b, w) -> {
        b.writeEnum(w.kind);
        b.writeUtf(w.what, LONGEST);
        b.writeInt(w.count);
    }, b -> new Wish(b.readEnum(Kind.class), b.readUtf(LONGEST), b.readInt()));

    @Override
    public Type<Wish> type() {
        return TYPE;
    }
}
