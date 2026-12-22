package dev.dynasty.strategy.economy;

import dev.dynasty.content.Good;

/** What scarcity does to a price. */
public final class Prices {
    private Prices() {
    }

    /**
     * @param good good
     * @param people civilians who shop here
     * @param demand smoothed daily demand, in thousandths of a unit
     * @param stock goods in store, in thousandths of a unit
     * @return pence per unit
     */
    public static long of(Good good, int people, long demand, long stock) {
        // Every good has some buyer somewhere, so nothing is ever worthless or priceless by accident.
        double wanted = Math.max(demand, 1.0 + people * 0.0005 * 100 / good.basePrice() * Market.UNIT);
        double scarcity = wanted * good.coverDays() / Math.max(1, stock);
        double factor = Math.clamp(StrictMath.pow(scarcity, EconomySystem.ELASTICITY), EconomySystem.MIN_PRICE, EconomySystem.MAX_PRICE);
        return Math.max(1, Math.round(good.basePrice() * factor));
    }
}
