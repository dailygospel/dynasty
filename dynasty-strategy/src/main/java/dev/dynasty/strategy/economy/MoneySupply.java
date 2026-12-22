package dev.dynasty.strategy.economy;

/**
 * The money ledger. Coins only enter through {@link #mint} and only leave through {@link #retire}; everything else is
 * a transfer. So the sum of every purse and treasury always equals {@link #circulating()}, to the penny.
 *
 * @param minted pence ever minted
 * @param retired pence ever worn out or lost
 */
public record MoneySupply(long minted, long retired) {
    /** @return pence that must exist right now */
    public long circulating() {
        return minted - retired;
    }

    /**
     * @param pence coins created
     * @return updated ledger
     */
    public MoneySupply mint(long pence) {
        return new MoneySupply(Math.addExact(minted, pence), retired);
    }

    /**
     * @param pence coins destroyed
     * @return updated ledger
     */
    public MoneySupply retire(long pence) {
        return new MoneySupply(minted, Math.addExact(retired, pence));
    }
}
