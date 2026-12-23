package dev.dynasty.strategy.travel;

import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.ContinentMap;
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
        return Wayfaring.position(map, at, route, along + further);
    }
}
