package dev.dynasty.mod.combat.net;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * A blow met something: the cue for sparks, hit-stop and a shaken camera.
 *
 * @param kind how it was met
 * @param attacker entity id; -1 if nobody
 * @param victim entity id; -1 for a wall
 * @param at where
 * @param heavy whether it was a heavy one
 * @param missile whether it was an arrow
 */
public record CombatFx(Kind kind, int attacker, int victim, Vec3 at, boolean heavy, boolean missile) implements CustomPacketPayload {
    /** Ways to meet a blow. */
    public enum Kind { FLESH, SEAR, BLOCK, PERFECT, BROKEN, WALL, WARNING, LANCE }

    /** Payload type. */
    public static final Type<CombatFx> TYPE = new Type<>(DynastyMod.id("combat_fx"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, CombatFx> CODEC = StreamCodec.of((b, f) -> {
        b.writeEnum(f.kind);
        b.writeInt(f.attacker);
        b.writeInt(f.victim);
        Vec3.STREAM_CODEC.encode(b, f.at);
        b.writeBoolean(f.heavy);
        b.writeBoolean(f.missile);
    }, b -> new CombatFx(b.readEnum(Kind.class), b.readInt(), b.readInt(), Vec3.STREAM_CODEC.decode(b), b.readBoolean(), b.readBoolean()));

    @Override
    public Type<CombatFx> type() {
        return TYPE;
    }
}
