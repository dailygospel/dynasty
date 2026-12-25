package dev.dynasty.mod.combat.net;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What a fighter is doing, for everybody who sees it.
 *
 * @param entity entity id
 * @param serial grows with every new action
 * @param act what it does
 * @param clip animation that shows it
 * @param spell spell that is being cast; empty for everything else
 * @param tick ticks since it began
 * @param holding whether a heavy attack is being held back
 * @param stamina 0 to 100
 * @param poise share of balance left, 0 to 100
 * @param exhausted whether it is out of breath
 */
public record FighterState(int entity, int serial, Act act, String clip, String spell, int tick, boolean holding,
                           int stamina, int poise, boolean exhausted) implements CustomPacketPayload {
    /** Payload type. */
    public static final Type<FighterState> TYPE = new Type<>(DynastyMod.id("fighter_state"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, FighterState> CODEC = StreamCodec.of((b, s) -> {
        b.writeVarInt(s.entity);
        b.writeVarInt(s.serial);
        b.writeEnum(s.act);
        b.writeUtf(s.clip);
        b.writeUtf(s.spell);
        b.writeVarInt(s.tick);
        b.writeBoolean(s.holding);
        b.writeByte(s.stamina);
        b.writeByte(s.poise);
        b.writeBoolean(s.exhausted);
    }, b -> new FighterState(b.readVarInt(), b.readVarInt(), b.readEnum(Act.class), b.readUtf(), b.readUtf(), b.readVarInt(), b.readBoolean(),
            b.readByte(), b.readByte(), b.readBoolean()));

    /**
     * @param entity entity id
     * @param f its fighter
     * @return the state to send
     */
    public static FighterState of(int entity, Fighter f) {
        return new FighterState(entity, f.serial(), f.act(), f.clip().name(), f.casting() == null ? "" : f.casting().id(), f.actTick(),
                f.isHolding(), (int) Math.round(f.stamina()), (int) Math.round(f.poiseShare() * 100), f.isExhausted());
    }

    @Override
    public Type<FighterState> type() {
        return TYPE;
    }
}
