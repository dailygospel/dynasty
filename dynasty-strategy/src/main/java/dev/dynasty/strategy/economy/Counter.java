package dev.dynasty.strategy.economy;

import dev.dynasty.content.Good;
import dev.dynasty.strategy.realm.Settlement;

/**
 * A market stall as a traveller meets it. The merchant keeps a margin, and every unit that changes hands moves the price
 * a little, so nobody can empty a town at one price.
 */
public final class Counter {
    /** The merchant asks this much of the going price. */
    public static final double ASK = 1.10;
    /** The merchant pays this much of it. */
    public static final double BID = 0.88;
    /** Merchants never sell the last days of bread. */
    private static final double RESERVE_DAYS = 2;

    private Counter() {
    }

    /**
     * What a deal comes to.
     *
     * @param units units that change hands
     * @param pence what they cost, or bring
     */
    public record Deal(int units, long pence) {
    }

    /**
     * @param s settlement
     * @param good good
     * @param units units wanted
     * @return what a traveller can buy, at most {@code units}, and what it costs
     */
    public static Deal buy(Settlement s, Good good, int units) {
        long stock = s.market().stock().get(good);
        long demand = s.market().demand().get(good);
        long keep = (long) (demand * RESERVE_DAYS);
        long pence = 0;
        int n = 0;
        while (n < units && stock - Market.UNIT >= keep) {
            pence += (long) Math.ceil(Prices.of(good, s.population(), demand, stock) * ASK);
            stock -= Market.UNIT;
            n++;
        }
        return new Deal(n, pence);
    }

    /**
     * @param s settlement
     * @param good good
     * @param units units on offer
     * @return what the merchants take, at most {@code units}, and what they pay; they stop when a tenth of the town's coin is gone
     */
    public static Deal sell(Settlement s, Good good, int units) {
        long stock = s.market().stock().get(good);
        long demand = s.market().demand().get(good);
        long most = s.purse() / 10;
        long pence = 0;
        int n = 0;
        while (n < units) {
            stock += Market.UNIT;
            long next = (long) Math.floor(Prices.of(good, s.population(), demand, stock) * BID);
            if (pence + next > most) {
                break;
            }
            pence += next;
            n++;
        }
        return new Deal(n, pence);
    }
}
