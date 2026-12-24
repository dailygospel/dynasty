package dev.dynasty.strategy.holding;

import dev.dynasty.content.Good;
import dev.dynasty.strategy.economy.GoodVector;
import dev.dynasty.strategy.id.SettlementId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What somebody who plays has made of a settlement they hold. Settlements nobody plays have none.
 *
 * @param settlement the holding
 * @param buildings what has been built there, by number
 * @param stores building materials and the like that belong to its lord, in whole units
 * @param policies standing orders, sorted
 * @param garrison how many soldiers its lord wants to pay for
 * @param governor who looks after it
 * @param matter what waits for an answer
 * @param quiet day up to which nothing new comes up
 * @param tidings the latest news, oldest first
 * @param next number of the next building
 * @param told number of all news there has ever been, so that nobody hears the same twice
 */
public record Estate(SettlementId settlement, List<Building> buildings, GoodVector stores, List<Policy> policies, Garrison garrison,
                     Optional<Governor> governor, Optional<Matter> matter, long quiet, List<Tidings> tidings, int next, int told) {
    private static final int REMEMBERED = 14;

    /** Defensive copies. */
    public Estate {
        buildings = List.copyOf(buildings);
        policies = policies.stream().distinct().sorted().toList();
        tidings = List.copyOf(tidings);
    }

    /**
     * @param settlement holding
     * @param goods number of goods there are
     * @param day today
     * @return an estate where nothing has been done yet
     */
    static Estate fresh(SettlementId settlement, int goods, long day) {
        return new Estate(settlement, List.of(), GoodVector.zero(goods), List.of(), Garrison.HALF, Optional.empty(), Optional.empty(), day + 1, List.of(), 0, 0);
    }

    /**
     * @param id number
     * @return that building
     */
    public Optional<Building> building(int id) {
        return buildings.stream().filter(b -> b.id() == id).findFirst();
    }

    /**
     * @param function what for
     * @return whether a building for it stands
     */
    public boolean has(String function) {
        return buildings.stream().anyMatch(b -> b.stands() && b.function().equals(function));
    }

    /**
     * @param function what for
     * @return how many there are, whether they stand or not
     */
    public int count(String function) {
        return (int) buildings.stream().filter(b -> b.function().equals(function)).count();
    }

    /** @return how many building sites there are */
    public int sites() {
        return (int) buildings.stream().filter(b -> b.state() == Building.State.RAISING).count();
    }

    Estate add(Building b) {
        List<Building> l = new ArrayList<>(buildings);
        l.add(b);
        return new Estate(settlement, l, stores, policies, garrison, governor, matter, quiet, tidings, next + 1, told);
    }

    Estate with(Building b) {
        return new Estate(settlement, buildings.stream().map(o -> o.id() == b.id() ? b : o).toList(), stores, policies, garrison, governor, matter, quiet, tidings, next, told);
    }

    Estate without(int id) {
        return new Estate(settlement, buildings.stream().filter(o -> o.id() != id).toList(), stores, policies, garrison, governor, matter, quiet, tidings, next, told);
    }

    Estate withStores(Good g, long change) {
        long[] v = stores.toArray();
        v[g.index()] = Math.max(0, v[g.index()] + change);
        return new Estate(settlement, buildings, GoodVector.of(v), policies, garrison, governor, matter, quiet, tidings, next, told);
    }

    Estate with(Policy p, boolean on) {
        List<Policy> l = new ArrayList<>(policies);
        l.remove(p);
        if (on) {
            l.add(p);
        }
        return new Estate(settlement, buildings, stores, l, garrison, governor, matter, quiet, tidings, next, told);
    }

    Estate with(Garrison g) {
        return new Estate(settlement, buildings, stores, policies, g, governor, matter, quiet, tidings, next, told);
    }

    Estate withGovernor(Optional<Governor> g) {
        return new Estate(settlement, buildings, stores, policies, garrison, g, matter, quiet, tidings, next, told);
    }

    Estate asked(Matter m) {
        return new Estate(settlement, buildings, stores, policies, garrison, governor, Optional.of(m), quiet, tidings, next, told);
    }

    Estate settled(long until) {
        return new Estate(settlement, buildings, stores, policies, garrison, governor, Optional.empty(), until, tidings, next, told);
    }

    Estate tell(long day, Tidings.Kind kind, String... args) {
        List<Tidings> l = new ArrayList<>(tidings);
        l.add(new Tidings(day, kind, List.of(args)));
        if (l.size() > REMEMBERED) {
            l.removeFirst();
        }
        return new Estate(settlement, buildings, stores, policies, garrison, governor, matter, quiet, l, next, told + 1);
    }

    /** What is left once its lord is gone: the houses stand, but nobody gives orders and no work goes on. */
    Estate abandoned() {
        return new Estate(settlement, buildings.stream().filter(b -> b.state() != Building.State.RAISING).toList(), stores, List.of(), Garrison.HALF,
                Optional.empty(), Optional.empty(), quiet, tidings, next, told);
    }

    /** @return whether anybody still gives orders here */
    boolean isRun() {
        return !policies.isEmpty() || governor.isPresent() || matter.isPresent() || sites() > 0;
    }
}
