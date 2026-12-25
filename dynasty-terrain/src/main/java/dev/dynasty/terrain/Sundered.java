package dev.dynasty.terrain;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** The places under the land that the story of the broken crown leads to. Which they are depends on the land. */
public enum Sundered {
    /** Where a garrison that burned still stands guard over a shard: a mild vault, not far from home. */
    IMPERIAL,
    /** Where a king was buried with a shard in his crown. */
    BARROW,
    /** Where a shard hangs over the water, and somebody counts further than twelve. */
    WELL,
    /** Where the last Chancellor keeps her papers. */
    ARCHIVE,
    /** Where all the wells meet, and the last emperor sits. */
    HEART;

    /** @return its name in texts and marks */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Picks a place for every part of the story. No two parts share one.
     *
     * @param all places that can still be used
     * @param before parts that have their place already, by its position among the map's places of interest
     * @param x block x of home
     * @param z block z of home
     * @return a place for each part; a part is missing only if there are not enough places
     */
    public static Map<Sundered, Delve> cast(List<Delve> all, Map<Sundered, Integer> before, double x, double z) {
        Map<Sundered, Delve> out = new EnumMap<>(Sundered.class);
        before.forEach((part, place) -> all.stream().filter(d -> d.place() == place).findFirst().ifPresent(d -> out.put(part, d)));
        Comparator<Delve> near = Comparator.comparingDouble(d -> Math.hypot(d.x() - x, d.z() - z));
        Comparator<Delve> mild = Comparator.comparingInt(Delve::tier).thenComparing(near);
        // The deepest place first, or a small land might give it away to somebody else.
        pick(out, HEART, all, "well", Comparator.comparingInt(Delve::tier).reversed().thenComparing(near.reversed()));
        pick(out, IMPERIAL, all, "vault", mild);
        pick(out, BARROW, all, "barrow", mild);
        pick(out, WELL, all, "well", mild);
        pick(out, ARCHIVE, all, "vault", mild);
        return out;
    }

    /** The first in some order of the kind that fits, or of any other kind if there is none left. */
    private static void pick(Map<Sundered, Delve> out, Sundered part, List<Delve> all, String kind, Comparator<Delve> order) {
        if (out.containsKey(part)) {
            return;
        }
        List<Delve> free = all.stream().filter(d -> out.values().stream().noneMatch(o -> o.place() == d.place())).toList();
        Optional<Delve> best = free.stream().filter(d -> d.kind().equals(kind)).min(order);
        best.or(() -> free.stream().min(order)).ifPresent(d -> out.put(part, d));
    }
}
