package dev.dynasty.strategy.economy;

/** Tax levied by a settlement's owner. */
public enum TaxPolicy {
    /** Half the usual rate; well liked. */
    LIGHT(50, 6),
    /** The usual rate. */
    STANDARD(100, 0),
    /** Squeezes the people. */
    HEAVY(170, -12);

    private final int rate;
    private final int loyalty;

    TaxPolicy(int rate, int loyalty) {
        this.rate = rate;
        this.loyalty = loyalty;
    }

    /** @return share of the settlement's coin taken per day, in ten-thousandths */
    public int rate() {
        return rate;
    }

    /** @return effect on target loyalty */
    public int loyalty() {
        return loyalty;
    }
}
