package dev.dynasty.mod.magic;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Something magical happened: the cue for light, embers and frost.
 *
 * @param kind what
 * @param spell spell id, or whose colours it has; may be empty
 * @param entity whom it happened to or who did it; -1 if nobody
 * @param at where
 * @param size how large, in blocks
 */
public record SpellFx(Kind kind, String spell, int entity, Vec3 at, float size) implements CustomPacketPayload {
    /** What can happen. */
    public enum Kind {
        /** A spell leaves the hand. */
        RELEASE,
        /** A missile bursts. */
        IMPACT,
        /** A wound closes. */
        HEAL,
        /** A ring of force runs along the ground. */
        WAVE,
        /** A bell strikes, seen as a trembling of the air. */
        TOLL,
        /** Lights wake up. */
        WAKE,
        /** A ward takes a blow, or bursts if the size is above one. */
        WARD,
        /** A great seal opens. */
        SEAL,
        /** Somebody dissolves into light or water. */
        FADE,
        /** The crown shard is taken or broken. */
        SHARD,
        /** Somebody rises out of black water. */
        RISE,
        /** An oath is sworn. */
        OATH,
        /** Lightning leaps from whoever it names to the place. */
        ARC,
        /** A ring of light runs outwards. */
        RADIANCE,
        /** Something closes around somebody: a ward, a mirror, a stone skin. */
        WRAP,
        /** Everything bad is washed off somebody. */
        CLEANSE,
        /** Something comes when it is called. */
        CALL,
        /** It goes again. */
        PART,
        /** Somebody leaps. */
        LEAP,
        /** They land, or the ground shakes for another reason. */
        LAND,
        /** A wall rises. */
        EARTH,
        /** A star falls. */
        STAR,
        /** A rune bursts. */
        RUNE,
        /** A wound opens. */
        BLOOD,
        /** What is worked into a weapon flares up where it hits. */
        BRAND,
        /** An enchantment is laid on a piece of gear. */
        INSCRIBE,
        /** A mage tower burns for a ritual; the size is 2 while it is being held and 1 while it works. */
        BEACON,
        /** Something will strike here in a moment; the size is how wide. */
        OMEN,
        /** It strikes. */
        ERUPT,
        /** The ground is torn here, and the ley comes out of it; lasts a little longer than a second. */
        RIFT
    }

    /** Payload type. */
    public static final Type<SpellFx> TYPE = new Type<>(DynastyMod.id("spell_fx"));
    /** Codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, SpellFx> CODEC = StreamCodec.of((b, f) -> {
        b.writeEnum(f.kind);
        b.writeUtf(f.spell);
        b.writeInt(f.entity);
        Vec3.STREAM_CODEC.encode(b, f.at);
        b.writeFloat(f.size);
    }, b -> new SpellFx(b.readEnum(Kind.class), b.readUtf(), b.readInt(), Vec3.STREAM_CODEC.decode(b), b.readFloat()));

    @Override
    public Type<SpellFx> type() {
        return TYPE;
    }
}
