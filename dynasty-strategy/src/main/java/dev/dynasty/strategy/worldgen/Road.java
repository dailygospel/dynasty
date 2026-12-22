package dev.dynasty.strategy.worldgen;

import dev.dynasty.strategy.id.SettlementId;
import java.util.List;

/**
 * A road between two settlements. Roads may share stretches; each still lists its full course.
 *
 * @param from one end
 * @param to other end
 * @param kind grade
 * @param points course from {@code from} to {@code to}, one point per grid cell
 * @param bridges river crossings
 * @param length travel length in blocks
 */
public record Road(SettlementId from, SettlementId to, Kind kind, List<Point> points, List<Point> bridges, double length) {
    /** Defensive copies. */
    public Road {
        points = List.copyOf(points);
        bridges = List.copyOf(bridges);
    }

    /** Road grades. */
    public enum Kind {
        /** Paved, joins two towns. */
        HIGHWAY,
        /** Joins a town or castle to its neighbours. */
        ROAD,
        /** Village path. */
        TRACK
    }

    /**
     * A block column.
     *
     * @param x block x
     * @param z block z
     */
    public record Point(int x, int z) {
    }
}
