package dev.dynasty.terrain;

import java.util.List;

/**
 * What the planner knows about a structure template: enough to find it a plot. Unrotated, the front faces south (+z).
 *
 * @param id template path below {@code data/dynasty/structure/}, e.g. {@code ostrane/village/cottage_a}
 * @param function what the building is for, e.g. {@code housing}
 * @param width size along x
 * @param height size along y
 * @param depth size along z
 * @param sink layers that belong below the ground surface
 * @param door x of the front door
 * @param anchors what people can do inside
 */
public record Blueprint(String id, String function, int width, int height, int depth, int sink, int door, List<Anchor> anchors) {
    /** Defensive copy. */
    public Blueprint {
        anchors = List.copyOf(anchors);
    }

    /**
     * @param turns clockwise quarter turns
     * @return size along x once turned
     */
    public int sizeX(int turns) {
        return (turns & 1) == 0 ? width : depth;
    }

    /**
     * @param turns clockwise quarter turns
     * @return size along z once turned
     */
    public int sizeZ(int turns) {
        return (turns & 1) == 0 ? depth : width;
    }

    /** X of a local column once turned, relative to the turned north-west corner. */
    int turnedX(int x, int z, int turns) {
        return switch (turns & 3) {
            case 0 -> x;
            case 1 -> depth - 1 - z;
            case 2 -> width - 1 - x;
            default -> z;
        };
    }

    /** Z of a local column once turned, relative to the turned north-west corner. */
    int turnedZ(int x, int z, int turns) {
        return switch (turns & 3) {
            case 0 -> z;
            case 1 -> x;
            case 2 -> depth - 1 - z;
            default -> width - 1 - x;
        };
    }
}
