package dev.dynasty.rpg.standing;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** How one player stands with crowns and lords. Changed on the server only; saved with their saga. */
public final class Standing {
    /** Neither honour nor a lord's regard goes beyond this, up or down. */
    public static final int MOST = 100;
    /** Days a sword for hire has promised to stay. */
    public static final int TERM = 12;
    /** Honour lost by whoever breaks an oath of fealty. */
    public static final int PERJURY = 40;
    /** Honour lost by a sword for hire who leaves before the term is up. */
    public static final int DESERTION = 10;

    private int honour;
    private int influence;
    private int crown = -1;
    private int clan = -1;
    private boolean seated;
    private boolean crowned;
    private long since;
    private int merit;
    private final Map<Integer, Integer> regard = new TreeMap<>();

    /** @return reputation for keeping one's word, -100 to 100 */
    public int honour() {
        return honour;
    }

    /** @param change honour won or lost */
    public void honour(int change) {
        honour = Math.clamp(honour + change, -MOST, MOST);
    }

    /** @return political currency */
    public int influence() {
        return influence;
    }

    /**
     * @param change influence won, or spent if negative
     * @return whether there was enough; if not, nothing changed
     */
    public boolean influence(int change) {
        if (influence + change < 0) {
            return false;
        }
        influence += change;
        return true;
    }

    /**
     * @param lord a lord's number
     * @return how they feel about what the player did to them or for them, -100 to 100
     */
    public int regard(int lord) {
        return regard.getOrDefault(lord, 0);
    }

    /**
     * @param lord a lord's number
     * @param change what is won or lost
     */
    public void regard(int lord, int change) {
        regard.put(lord, Math.clamp(regard(lord) + change, -MOST, MOST));
    }

    /** @return every lord met so far, with their regard */
    public Map<Integer, Integer> acquaintances() {
        return Collections.unmodifiableMap(regard);
    }

    /** @param lord a lord who from now on is an acquaintance */
    public void meet(int lord) {
        regard.putIfAbsent(lord, 0);
    }

    // ---- service

    /** @return number of the kingdom served; -1 if none */
    public int crown() {
        return crown;
    }

    /** @return number of the player's own house; -1 before they swore fealty */
    public int clan() {
        return clan;
    }

    /** @return whether the player serves for pay */
    public boolean isHired() {
        return crown >= 0 && clan < 0;
    }

    /** @return whether they hold a castle or a town */
    public boolean isSeated() {
        return seated;
    }

    /** @param now whether they hold a castle or a town */
    public void seat(boolean now) {
        seated = now;
    }

    /** @return whether they wear a crown of their own */
    public boolean isCrowned() {
        return crowned;
    }

    /** @param now whether they wear a crown of their own */
    public void reign(boolean now) {
        crowned = now;
    }

    /** @return whether the player has sworn fealty, or did before they took a crown: they have a house of their own */
    public boolean isSworn() {
        return clan >= 0;
    }

    /** @return deeds done for the crown since entering its service */
    public int merit() {
        return merit;
    }

    /**
     * @param today day
     * @return days in this crown's service
     */
    public long served(long today) {
        return crown < 0 ? 0 : today - since;
    }

    /**
     * Takes a crown's silver.
     *
     * @param kingdom which
     * @param today day
     */
    public void enlist(int kingdom, long today) {
        if (isSworn()) {
            throw new IllegalStateException("A vassal cannot hire out");
        }
        crown = kingdom;
        since = today;
        merit = 0;
    }

    /**
     * Leaves the service of a crown. Going early is remembered.
     *
     * @param today day
     * @return honour it cost
     */
    public int discharge(long today) {
        if (!isHired()) {
            return 0;
        }
        int cost = served(today) < TERM ? DESERTION : 0;
        honour(-cost);
        crown = -1;
        merit = 0;
        return cost;
    }

    /**
     * Swears fealty, for the first time or anew.
     *
     * @param kingdom to whom
     * @param house the player's house
     * @param today day
     */
    public void swear(int kingdom, int house, long today) {
        if (isSworn() && crown != kingdom) {
            honour(-PERJURY);
        }
        crown = kingdom;
        clan = house;
        since = today;
        merit = 0;
    }

    /**
     * Takes back an oath, and puts on a crown.
     *
     * @param kingdom the new realm
     * @param today day
     */
    public void rebel(int kingdom, long today) {
        honour(-PERJURY);
        crown = kingdom;
        crowned = true;
        since = today;
        merit = 0;
    }

    /**
     * The crown one served is gone, or one's land has passed to another. Nobody's word was broken.
     *
     * @param kingdom crown served from now on; -1 for none
     */
    public void pass(int kingdom) {
        crown = kingdom;
        merit = 0;
    }

    /**
     * Something was done for the crown one serves.
     *
     * @param worth how much it matters; also the influence it brings
     * @return whether anybody was there to be grateful
     */
    public boolean serve(int worth) {
        if (crown < 0) {
            return false;
        }
        merit += worth;
        influence += worth;
        return true;
    }

    /**
     * What a crown pays a hired captain per day, from which they pay their soldiers.
     *
     * @param soldiers soldiers who follow
     * @return pence
     */
    public static long retainer(long soldiers) {
        return 90 + 70 * soldiers;
    }
}
