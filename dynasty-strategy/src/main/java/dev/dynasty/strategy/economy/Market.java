package dev.dynasty.strategy.economy;

/**
 * A settlement's stores and prices.
 *
 * @param stock goods in store, in thousandths of a unit
 * @param demand smoothed daily demand, in thousandths of a unit
 * @param price pence per unit
 */
public record Market(GoodVector stock, GoodVector demand, GoodVector price) {
    /** Thousandths per unit. */
    public static final long UNIT = 1000;
}
