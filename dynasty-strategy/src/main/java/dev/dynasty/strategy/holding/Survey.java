package dev.dynasty.strategy.holding;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * What is found in a building: how many fittings of each kind, how much floor is under a roof and how high it is.
 *
 * @param found count by kind, {@link #ROOF} and {@link #HEIGHT} among them
 */
public record Survey(Map<String, Integer> found) {
    /** Floor somebody can stand on with a roof over their head, in blocks. */
    public static final String ROOF = "roof";
    /** Blocks from the lowest to the highest that somebody has put there. */
    public static final String HEIGHT = "height";
    /** What somebody may mark out as one building, in blocks along each side. */
    public static final int SMALLEST = 3;
    /** The longest side. */
    public static final int LARGEST = 48;

    /** What stands at a place. */
    public enum Cell {
        /** Nothing that is in the way of anybody. */
        OPEN,
        /** Something that keeps the rain out and can be stood on. */
        FIRM,
        /** Neither. */
        OTHER
    }

    /** The world as the surveyor sees it. */
    public interface Sight {
        /**
         * @param x block
         * @param y block
         * @param z block
         * @return what is there
         */
        Cell cell(int x, int y, int z);

        /**
         * @param x block
         * @param y block
         * @param z block
         * @return the kind of fitting that is there; empty if it is none
         */
        String fitting(int x, int y, int z);
    }

    /** Sorted defensive copy. */
    public Survey {
        found = java.util.Collections.unmodifiableMap(new TreeMap<>(found));
    }

    /**
     * Looks a building over.
     *
     * @param box where
     * @param sight the world
     * @return what is found
     */
    public static Survey of(Box box, Sight sight) {
        Map<String, Integer> found = new TreeMap<>();
        int roofed = 0;
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int x = box.x0(); x <= box.x1(); x++) {
            for (int z = box.z0(); z <= box.z1(); z++) {
                boolean cover = false;
                boolean room = false;
                int open = 0;
                for (int y = box.y1(); y >= box.y0(); y--) {
                    Cell c = sight.cell(x, y, z);
                    String kind = sight.fitting(x, y, z);
                    if (!kind.isEmpty()) {
                        found.merge(kind, 1, Integer::sum);
                    }
                    if (c != Cell.OPEN) {
                        low = Math.min(low, y);
                        high = Math.max(high, y);
                    }
                    if (c == Cell.FIRM) {
                        room |= cover && open >= 2;
                        cover = true;
                        open = 0;
                    } else {
                        open = c == Cell.OPEN ? open + 1 : 0;
                    }
                }
                // The floor may be the ground just below what was marked out.
                room |= cover && open >= 2 && sight.cell(x, box.y0() - 1, z) == Cell.FIRM;
                roofed += room ? 1 : 0;
            }
        }
        found.put(ROOF, roofed);
        found.put(HEIGHT, high < low ? 0 : high - low + 1);
        return new Survey(found);
    }

    /**
     * @param type kind of building
     * @return what it still lacks to count as one, by kind; empty if it lacks nothing
     */
    public Map<String, Integer> missing(BuildingType type) {
        Map<String, Integer> out = new LinkedHashMap<>();
        type.needs().forEach((k, v) -> {
            int lack = v - found.getOrDefault(k, 0);
            if (lack > 0) {
                out.put(k, lack);
            }
        });
        return out;
    }
}
