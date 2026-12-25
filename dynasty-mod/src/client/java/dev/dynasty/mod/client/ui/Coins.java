package dev.dynasty.mod.client.ui;

import net.minecraft.network.chat.Component;

/** Money in words: a crown is a hundred pence. */
public final class Coins {
    private Coins() {
    }

    /**
     * @param pence an amount
     * @return crowns and pence, in the player's language
     */
    public static Component of(long pence) {
        long crowns = pence / 100;
        long rest = pence % 100;
        return crowns == 0 ? Component.translatable(rest == 1 ? "dynasty.money.penny" : "dynasty.money.pence", rest)
                : rest == 0 ? Component.translatable(crowns == 1 ? "dynasty.money.crown" : "dynasty.money.crowns", crowns, rest) : Component.translatable("dynasty.money.both", crowns, rest);
    }

    /**
     * @param pence an amount
     * @return the same amount as short as it can be, for narrow columns
     */
    public static Component brief(long pence) {
        long crowns = pence / 100;
        long rest = pence % 100;
        return crowns == 0 ? Component.translatable("dynasty.money.brief.pence", rest)
                : rest == 0 ? Component.translatable("dynasty.money.brief.crowns", crowns) : Component.translatable("dynasty.money.brief.both", crowns, rest);
    }
}
