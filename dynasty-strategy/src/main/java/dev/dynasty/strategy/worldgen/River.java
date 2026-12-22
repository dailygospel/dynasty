package dev.dynasty.strategy.worldgen;

import java.util.List;

/**
 * A river, listed from source to mouth. Its surface never rises downstream.
 *
 * @param points course
 */
public record River(List<Point> points) {
    /** Defensive copy. */
    public River {
        points = List.copyOf(points);
    }

    /**
     * One point on the course.
     *
     * @param x block x
     * @param z block z
     * @param surfaceY water surface height in blocks
     * @param width channel width in blocks
     */
    public record Point(int x, int z, double surfaceY, double width) {
    }
}
