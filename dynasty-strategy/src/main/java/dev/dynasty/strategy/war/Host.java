package dev.dynasty.strategy.war;

import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import java.util.List;

/**
 * An army: the contingents of several lords under one marshal.
 *
 * @param id id
 * @param crown whose it is
 * @param against whom it is raised against
 * @param marshal who commands
 * @param stage what it is doing
 * @param contingents who belongs to it, the marshal's own first
 * @param at settlement it rests in, or left last
 * @param route settlements still to pass, the goal last
 * @param along blocks covered on the way to the first of them
 * @param until strategic tick at which it stops waiting
 * @param garrison whether these are the people of a besieged place, who go nowhere
 */
public record Host(int id, KingdomId crown, KingdomId against, LordId marshal, Stage stage, List<Contingent> contingents, SettlementId at,
                   List<SettlementId> route, double along, long until, boolean garrison) {
    /** What a host can be doing. */
    public enum Stage {
        /** Lords are on their way to where it gathers. */
        GATHERING,
        /** On the road to the enemy. */
        MARCHING,
        /** Arrived, with nobody there to fight. */
        WAITING,
        /** Drawn up across from the enemy. */
        FACING,
        /** Camped before walls. */
        BESIEGING,
        /** Going home. */
        HOMEWARD
    }

    /** A host that takes the field. */
    Host(int id, KingdomId crown, KingdomId against, LordId marshal, Stage stage, List<Contingent> contingents, SettlementId at, List<SettlementId> route, double along,
         long until) {
        this(id, crown, against, marshal, stage, contingents, at, route, along, until, false);
    }

    /** Defensive copies. */
    public Host {
        contingents = List.copyOf(contingents);
        route = List.copyOf(route);
    }

    /** @return everybody who has joined it */
    public Roster troops() {
        Roster r = Roster.NONE;
        for (Contingent c : contingents) {
            if (c.arrived()) {
                r = r.plus(c.troops());
            }
        }
        return r;
    }

    /** @return everybody who has been called, those still on their way included */
    public Roster called() {
        Roster r = Roster.NONE;
        for (Contingent c : contingents) {
            r = r.plus(c.troops());
        }
        return r;
    }

    /**
     * @param lord somebody
     * @return whether they are with it, be it still on the way
     */
    public boolean has(LordId lord) {
        return contingents.stream().anyMatch(c -> c.lord().equals(lord));
    }

    /** @return where it is going, or where it is */
    public SettlementId goal() {
        return route.isEmpty() ? at : route.getLast();
    }

    Host with(Stage next, long wait) {
        return new Host(id, crown, against, marshal, next, contingents, at, route, along, wait, garrison);
    }

    Host with(List<Contingent> next) {
        return new Host(id, crown, against, marshal, stage, next, at, route, along, until, garrison);
    }

    Host led(LordId by) {
        return new Host(id, crown, against, by, stage, contingents, at, route, along, until, garrison);
    }

    Host moved(SettlementId place, List<SettlementId> way, double far) {
        return new Host(id, crown, against, marshal, stage, contingents, place, way, far, until, garrison);
    }
}
