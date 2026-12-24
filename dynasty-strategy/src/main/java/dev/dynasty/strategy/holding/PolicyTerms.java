package dev.dynasty.strategy.holding;

/**
 * What a policy does and costs.
 *
 * @param boons what it changes
 * @param price pence a day for every hundred people
 */
public record PolicyTerms(Boons boons, long price) {
}
