package dev.dynasty.strategy.travel;

import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Road;
import java.util.List;

/**
 * A lord and the soldiers who ride along.
 *
 * @param leader who leads
 * @param soldiers how many follow
 * @param at settlement it rests in, or left last
 * @param route settlements still to pass, the goal last; empty while resting
 * @param along blocks covered on the way to the first of them
 * @param restUntil strategic tick at which a resting party moves on
 */
public record Party(LordId leader, int soldiers, SettlementId at, List<SettlementId> route, double along, long restUntil) {
    /** Defensive copy. */
    public Party {
        route = List.copyOf(route);
    }

    /** @return whether it is between settlements */
    public boolean marching() {
        return !route.isEmpty();
    }

    /** @return where it is going, or where it rests */
    public SettlementId goal() {
        return route.isEmpty() ? at : route.get(route.size() - 1);
    }

    /**
     * @param count soldiers
     * @return updated party
     */
    public Party withSoldiers(int count) {
        return new Party(leader, count, at, route, along, restUntil);
    }

    /**
     * @param map continent
     * @param further blocks beyond where the party is, for the time between two strategic hours
     * @return where the party is, in blocks: x, z and heading x, z
     */
    public double[] position(ContinentMap map, double further) {
        if (!marching()) {
            return new double[] {map.site(at).x(), map.site(at).z(), 0, 1};
        }
        Road road = Wayfaring.road(map, at, route.get(0));
        boolean forth = road.from().equals(at);
        List<Road.Point> points = forth ? road.points() : road.points().reversed();
        double left = along + further;
        for (int i = 1; i < points.size(); i++) {
            Road.Point a = points.get(i - 1);
            Road.Point b = points.get(i);
            double step = StrictMath.hypot(b.x() - a.x(), b.z() - a.z());
            if (left <= step && step > 0) {
                double t = left / step;
                return new double[] {a.x() + t * (b.x() - a.x()), a.z() + t * (b.z() - a.z()), (b.x() - a.x()) / step, (b.z() - a.z()) / step};
            }
            left -= step;
        }
        Road.Point end = points.get(points.size() - 1);
        return new double[] {end.x(), end.z(), 0, 1};
    }
}
