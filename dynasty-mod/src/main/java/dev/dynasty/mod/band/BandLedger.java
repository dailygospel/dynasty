package dev.dynasty.mod.band;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.mod.DynastyMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Remembers which hideouts are manned and which were beaten, and when. Saved with the world, like the people it counts. */
final class BandLedger extends SavedData {
    /** Ticks until new outlaws move into a beaten camp: five days. */
    static final long RETURN = 5 * 24000;

    private record Entry(int alive, long beatenAt) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("alive").forGetter(Entry::alive),
                Codec.LONG.fieldOf("beaten_at").forGetter(Entry::beatenAt)).apply(i, Entry::new));
    }

    private static final Codec<BandLedger> CODEC = Codec.unboundedMap(Codec.STRING, Entry.CODEC).fieldOf("bands").codec()
            .xmap(BandLedger::new, l -> l.written());
    private static final SavedDataType<BandLedger> TYPE = new SavedDataType<>(DynastyMod.id("bands"), BandLedger::new, CODEC,
            DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);

    private final Map<Integer, Entry> bands = new HashMap<>();

    BandLedger() {
    }

    private BandLedger(Map<String, Entry> written) {
        written.forEach((k, v) -> bands.put(Integer.parseInt(k), v));
    }

    private Map<String, Entry> written() {
        Map<String, Entry> out = new HashMap<>();
        bands.forEach((k, v) -> out.put(k.toString(), v));
        return out;
    }

    static BandLedger of(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(TYPE);
    }

    /** Whether nobody has camped there yet, or the last band was beaten long enough ago. */
    boolean isDue(int band, long now) {
        Entry e = bands.get(band);
        return e == null || e.alive <= 0 && now - e.beatenAt > RETURN;
    }

    boolean knows(int band) {
        return bands.containsKey(band);
    }

    void settle(int band, int size, long now) {
        bands.put(band, new Entry(size, now));
        setDirty();
    }

    void fallen(int band, long now) {
        Entry e = bands.get(band);
        if (e != null) {
            bands.put(band, new Entry(e.alive - 1, now));
            setDirty();
        }
    }
}
