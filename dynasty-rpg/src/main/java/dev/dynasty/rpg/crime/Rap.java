package dev.dynasty.rpg.crime;

import java.util.Map;
import java.util.TreeMap;

/** What a player is wanted for, place by place, and whether they sit in a cell for it. */
public final class Rap {
    /** Pence that being caught costs, whatever was taken. */
    public static final long FEE = 100;
    /** Pence for raising a hand against the watch. */
    public static final long RESISTING = 500;
    /** Pence for being found in somebody else's bed. Well above what an inn asks, or nobody would pay for one. */
    public static final long TRESPASS = 600;
    /** Pence for a dead guard. */
    public static final long BLOOD = 2000;
    /** Pence for walking out of a cell uninvited. */
    public static final long ESCAPE = 400;
    /** Days after which a place has other worries. */
    public static final int MEMORY = 14;
    /** Pence one day in a cell makes up for. */
    private static final long PER_DAY = 1000;
    private static final int LONGEST = 3;

    /** One place's account. */
    private static final class Charge {
        private long fine;
        private long day;
        private Map<String, Integer> goods = new TreeMap<>();
    }

    private final Map<Integer, Charge> charges = new TreeMap<>();
    /** The place whose guards locked the player up, and the place where the cell is; -1 if they are free. */
    private int by = -1;
    private int cell = -1;

    private Charge at(int place, long day) {
        fine(place, day);
        Charge c = charges.computeIfAbsent(place, p -> new Charge());
        c.day = day;
        return c;
    }

    /**
     * Somebody saw the player steal.
     *
     * @param place settlement
     * @param goods what was taken, by item
     * @param worth what that is worth
     * @param day today
     */
    public void steal(int place, Map<String, Integer> goods, long worth, long day) {
        Charge c = at(place, day);
        c.fine += (c.fine == 0 ? FEE : 0) + 2 * worth;
        goods.forEach((item, n) -> c.goods.merge(item, n, Integer::sum));
    }

    /**
     * Something worse than stealing.
     *
     * @param place settlement
     * @param pence what it adds to the fine
     * @param day today
     */
    public void add(int place, long pence, long day) {
        at(place, day).fine += pence;
    }

    /**
     * @param place settlement
     * @param day today
     * @return pence the player owes there; 0 if nobody is looking for them, or no longer
     */
    public long fine(int place, long day) {
        Charge c = charges.get(place);
        if (c != null && day - c.day >= MEMORY && by != place) {
            charges.remove(place);
            return 0;
        }
        return c == null ? 0 : c.fine;
    }

    /**
     * @param fine pence
     * @return nights in a cell that make up for it
     */
    public static int nights(long fine) {
        return Math.clamp((fine + PER_DAY - 1) / PER_DAY, 1, LONGEST);
    }

    /**
     * What was taken goes back, or as much of it as is still there. The fine stands.
     *
     * @param place settlement
     * @return what was taken there, by item
     */
    public Map<String, Integer> restore(int place) {
        Charge c = charges.get(place);
        if (c == null) {
            return Map.of();
        }
        Map<String, Integer> goods = c.goods;
        c.goods = new TreeMap<>();
        return goods;
    }

    /** @param place settlement that has nothing against the player any more */
    public void clear(int place) {
        charges.remove(place);
    }

    /**
     * @param by settlement that wants the player there
     * @param cell settlement in whose tower the cell is
     */
    public void lock(int by, int cell) {
        this.by = by;
        this.cell = cell;
    }

    /** The player is out, one way or another. */
    public void unlock() {
        by = -1;
        cell = -1;
    }

    /** @return whether the player sits in a cell */
    public boolean isLocked() {
        return by >= 0;
    }

    /** @return the settlement that locked them up; -1 if they are free */
    public int by() {
        return by;
    }

    /** @return the settlement in whose tower the cell is; -1 if they are free */
    public int cell() {
        return cell;
    }
}
