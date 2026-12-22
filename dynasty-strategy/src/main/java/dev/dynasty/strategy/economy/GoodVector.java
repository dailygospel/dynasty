package dev.dynasty.strategy.economy;

import dev.dynasty.content.Good;
import java.util.Arrays;

/** An immutable whole number per good, indexed by {@link Good#index()}. */
public final class GoodVector {
    private final long[] values;

    private GoodVector(long[] values) {
        this.values = values;
    }

    /**
     * @param values one value per good; copied
     * @return the vector
     */
    public static GoodVector of(long[] values) {
        return new GoodVector(values.clone());
    }

    /**
     * @param size number of goods
     * @return all zeroes
     */
    public static GoodVector zero(int size) {
        return new GoodVector(new long[size]);
    }

    /**
     * @param good good
     * @return its value
     */
    public long get(Good good) {
        return values[good.index()];
    }

    /** @return a copy of the values */
    public long[] toArray() {
        return values.clone();
    }

    /** @return number of goods */
    public int size() {
        return values.length;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof GoodVector v && Arrays.equals(values, v.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return Arrays.toString(values);
    }
}
